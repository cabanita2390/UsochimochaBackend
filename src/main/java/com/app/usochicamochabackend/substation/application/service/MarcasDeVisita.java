package com.app.usochicamochabackend.substation.application.service;

import com.app.usochicamochabackend.substation.application.dto.ElementoDeConjuntoResponse;
import com.app.usochicamochabackend.exception.BadRequestException;
import com.app.usochicamochabackend.substation.application.dto.ElementoMarcadoRequest;
import com.app.usochicamochabackend.substation.application.dto.ElementoOtroRequest;
import com.app.usochicamochabackend.substation.application.dto.MedidaValorRequest;
import com.app.usochicamochabackend.substation.infrastructure.entity.ConjuntoElementoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.ConjuntoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.DisciplinaEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.EjecucionElementoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.EjecucionEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.EjecucionMedidaEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.ElementoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.EquipoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.EstacionEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.MedidaEntity;
import com.app.usochicamochabackend.substation.infrastructure.repository.ConjuntoElementoRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.ConjuntoRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.ElementoRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Qué se intervino en una visita: los conjuntos marcados y, dentro de cada uno, los elementos con su equipo, su
 * problema, lo crítico y lo medido. Tolerante al registrar desde el móvil y estricto al editar (ver cada método).
 * Lo usan el registro y la edición de {@link SubstationService}.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class MarcasDeVisita {

    /** Tope del texto de un elemento que lo pide y del detalle del problema. */
    static final int LARGO_DETALLE = 500;

    private final ConjuntoRepository conjuntoRepository;
    private final ElementoRepository elementoRepository;
    private final ConjuntoElementoRepository conjuntoElementoRepository;
    private final CatalogoElementos catalogoElementos;
    private final CatalogoEquipos catalogoEquipos;
    private final CatalogoMedidas catalogoMedidas;

    /** Las marcas que la visita tiene guardadas. */
    static List<Marca> guardadas(EjecucionEntity visita) {
        return visita.getElementos().stream().map(Marca::de).toList();
    }

    /**
     * Conjuntos marcados en la visita, solo los de su disciplina. Al registrar desde el móvil
     * ({@code estricto = false}) un ID que no existe o es de otra disciplina se ignora: el registro
     * pudo hacerse sin señal con un catálogo viejo y rechazarlo lo dejaría reintentando para siempre.
     * Uno desactivado después sí se guarda: era válido cuando se marcó. Al editar
     * ({@code estricto = true}) cualquiera de esos casos es un 400.
     */
    Set<ConjuntoEntity> conjuntos(List<Long> ids, DisciplinaEntity disciplina, boolean estricto) {
        return deLaDisciplina(ids, conjuntoRepository.findAllById(idsSinNulos(ids)), ConjuntoEntity::getId,
                c -> c.getDisciplina().getId().equals(disciplina.getId()), "conjunto", disciplina, estricto);
    }

    /** Igual que {@link #conjuntos}, para los elementos. */
    private Set<ElementoEntity> elementosDe(List<Long> ids, DisciplinaEntity disciplina, boolean estricto) {
        return deLaDisciplina(ids, elementoRepository.findAllById(idsSinNulos(ids)), ElementoEntity::getId,
                e -> e.getDisciplina().getId().equals(disciplina.getId()), "elemento", disciplina, estricto);
    }

    /**
     * Un elemento marcado en la visita, con su conjunto (null = "sin conjunto"), su texto y el equipo
     * (null = sin equipo: visita vieja o conjunto sin equipos cargados).
     */
    record Marca(ConjuntoEntity conjunto, ElementoEntity elemento, String detalle, EquipoEntity equipo,
            boolean conHallazgo, String hallazgoDetalle, boolean critico, List<Medido> medidas, String estado, boolean intervenido) {
        Marca(ConjuntoEntity conjunto, ElementoEntity elemento, String detalle, EquipoEntity equipo) {
            this(conjunto, elemento, detalle, equipo, false, null, false, List.of(), null, true);
        }

        /** En una visita Conforme no hay problema que señalar (lo crítico, lo medido y el estado se quedan). */
        Marca sinHallazgo() {
            return new Marca(conjunto, elemento, detalle, equipo, false, null, critico, medidas, estado, intervenido);
        }

        /**
         * Solo se calificó cómo está, no se trabajó en él (V68): guarda el estado y, si ahí está el problema, lo que
         * se le encontró; lo demás es de un elemento intervenido.
         */
        Marca soloCalificada() {
            return new Marca(conjunto, elemento, null, equipo, conHallazgo, hallazgoDetalle, false, List.of(), estado, false);
        }

        String clave() {
            return (conjunto != null ? conjunto.getId() : 0) + ":" + (equipo != null ? equipo.getId() : 0) + ":"
                    + elemento.getId();
        }

        static Marca de(EjecucionElementoEntity fila) {
            return new Marca(fila.getConjunto(), fila.getElemento(), fila.getDetalle(), fila.getEquipo(),
                    Boolean.TRUE.equals(fila.getConHallazgo()), fila.getHallazgoDetalle(), Boolean.TRUE.equals(fila.getCritico()),
                    fila.getMedidas() == null ? List.of()
                            : fila.getMedidas().stream().map(x -> new Medido(x.getMedida(), x.getValor())).toList(),
                    fila.getEstado(), !Boolean.FALSE.equals(fila.getIntervenido()));
        }
    }

    /** Un valor medido en un elemento (D13), ya normalizado. */
    record Medido(MedidaEntity medida, String valor) {
    }

    /** En una visita Conforme ningún elemento queda con hallazgo (V57). */
    static List<Marca> soloConHallazgo(List<Marca> marcas, String resultado) {
        return "CONFORME".equals(resultado) ? marcas.stream().map(Marca::sinHallazgo).toList() : marcas;
    }

    /**
     * Elementos marcados en la visita, cada uno dentro de su conjunto. {@code conjuntos} son los
     * conjuntos marcados y puede crecer.
     * <ul>
     *   <li>Registro desde el móvil ({@code estricto = false}): nada se rechaza. Un elemento que ya no
     *   existe o es de otra disciplina se ignora; uno cuyo conjunto no se marcó agrega ese conjunto;
     *   uno cuyo conjunto no sirve queda "sin conjunto".</li>
     *   <li>Edición ({@code estricto = true}): cualquiera de esos casos es un 400, y el elemento debe
     *   pertenecer al conjunto (aunque después se haya quitado de él).</li>
     * </ul>
     * {@code elementoIdsSinConjunto} es lo que mandan los clientes anteriores al ajuste: conserva el
     * conjunto que el elemento ya tenía en {@code anteriores}. Si viene junto con la lista nueva (el
     * móvil al editar una visita vieja), son los elementos "sin conjunto" que esa visita conserva.
     */
    List<Marca> deLaVisita(List<ElementoMarcadoRequest> marcados, List<ElementoOtroRequest> otros,
            List<Long> elementoIdsSinConjunto, Set<ConjuntoEntity> conjuntos, DisciplinaEntity disciplina,
            EstacionEntity estacion, boolean estricto, List<EjecucionElementoEntity> anteriores) {
        Map<String, Marca> marcas = new LinkedHashMap<>();
        boolean conConjunto = marcados != null || otros != null;

        for (ElementoEntity e : elementosDe(elementoIdsSinConjunto, disciplina, estricto)) {
            List<EjecucionElementoEntity> previos = anteriores.stream()
                    .filter(a -> a.getElemento().getId().equals(e.getId()))
                    // Junto con la lista nueva solo vienen los "sin conjunto" de una visita vieja.
                    .filter(a -> !conConjunto || a.getConjunto() == null)
                    .toList();
            if (previos.isEmpty()) {
                Marca m = new Marca(null, e, null, null);
                marcas.put(m.clave(), m);
            } else {
                previos.forEach(a -> {
                    Marca m = Marca.de(a);
                    marcas.put(m.clave(), m);
                });
            }
        }
        if (!conConjunto) {
            return new ArrayList<>(marcas.values());
        }

        for (ElementoMarcadoRequest r : marcados == null ? List.<ElementoMarcadoRequest>of() : marcados) {
            if (r == null) {
                continue;
            }
            ElementoEntity elemento = r.elementoId() == null ? null
                    : elementoRepository.findById(r.elementoId())
                            .filter(e -> e.getDisciplina().getId().equals(disciplina.getId()))
                            .orElse(null);
            if (elemento == null) {
                if (estricto) {
                    throw new BadRequestException("elemento inválido para disciplina " + disciplina.getCodigo()
                            + ": id=" + r.elementoId());
                }
                log.warn("Elemento {} ignorado: no existe o no es de {}", r.elementoId(), disciplina.getCodigo());
                continue;
            }
            ConjuntoEntity conjunto = conjuntoDeLaMarca(r.conjuntoId(), conjuntos, disciplina, estricto);
            if (estricto && conjuntoElementoRepository
                    .findAllByConjunto_IdAndElemento_Id(conjunto.getId(), elemento.getId()).isEmpty()) {
                throw new BadRequestException("\"" + elemento.getNombre() + "\" no es un elemento de \""
                        + conjunto.getNombre() + "\"");
            }
            boolean conHallazgo = Boolean.TRUE.equals(r.conHallazgo());
            // Pregunta 21: solo cuenta donde la disciplina la hace (Eléctrico no la ve).
            boolean critico = Boolean.TRUE.equals(disciplina.getUsaCriticos()) && Boolean.TRUE.equals(r.critico());
            List<Medido> medidas = medidasDeLaMarca(r.medidas(), conjunto, elemento, estricto);
            // En un par la misma marca va al motor, a la bomba o a los dos, con todo lo suyo.
            for (EquipoEntity equipo : equiposDeLaMarca(estacion, conjunto, elemento, r.equipoId(), r.subsistemaId(),
                    r.parte(), disciplina, estricto, anteriores)) {
                Marca m = new Marca(conjunto, elemento, SubstationService.textoCorto(r.detalle(), LARGO_DETALLE), equipo,
                        conHallazgo, conHallazgo ? SubstationService.textoCorto(r.hallazgoDetalle(), LARGO_DETALLE) : null,
                        critico, medidas, estado(r.estado(), disciplina), true);
                if (m.estado() == null && r.estado() == null) {
                    m = conEstadoAnterior(m, anteriores); // un cliente que no conoce el estado no lo borra al editar
                }
                boolean intervenido = r.intervenido() != null ? r.intervenido() : intervenidoAntes(m, anteriores);
                if (!intervenido) {
                    if (m.estado() == null) {
                        log.warn("{} › {} sin intervenir y sin estado: no hay nada que guardar",
                                conjunto != null ? conjunto.getNombre() : "Sin conjunto", elemento.getNombre());
                        continue;
                    }
                    m = m.soloCalificada();
                    Marca otra = marcas.get(m.clave());
                    if (otra != null && otra.intervenido()) {
                        continue; // repetida: vale la que dice que se trabajó
                    }
                }
                marcas.put(m.clave(), m);
            }
        }

        // "Otro": el texto pasa a ser un elemento de ese conjunto (provisional) y el siguiente ya lo encuentra.
        for (ElementoOtroRequest r : otros == null ? List.<ElementoOtroRequest>of() : otros) {
            String texto = r == null ? null : SubstationService.textoCorto(r.texto(), SubstationService.LARGO_MAXIMO_OTRO);
            if (texto == null) {
                continue;
            }
            ConjuntoEntity conjunto = conjuntoDeLaMarca(r.conjuntoId(), conjuntos, disciplina, estricto);
            // Lo que el tipo del equipo ya trae («Breaker» en un motor cuyo tipo lo tiene) es ese componente: agregarlo al
            // conjunto lo dejaba dos veces.
            Map<EquipoEntity, ElementoEntity> delTipo = componentesDelTipo(estacion, conjunto, texto, r, disciplina);
            if (!delTipo.isEmpty()) {
                delTipo.forEach((equipo, componente) -> {
                    Marca m = new Marca(conjunto, componente, null, equipo, false, null, false, List.of(),
                            estado(r.estado(), disciplina), true);
                    marcas.merge(m.clave(), m, (antes, ahora) -> antes.intervenido() ? antes : ahora);
                });
                continue;
            }
            ElementoEntity elemento = catalogoElementos.elementoPorNombre(disciplina, texto, true);
            if (conjunto != null) {
                ConjuntoElementoEntity ce = catalogoElementos.agregarAConjunto(conjunto, elemento, true);
                // En un par el operario dice a qué va lo nuevo (sin decirlo, APK viejo: a los dos). Uno ya revisado
                // conserva el destino que le dio el administrador.
                if (Boolean.TRUE.equals(conjunto.getEsPar()) && ce.getDestino() == null && Boolean.TRUE.equals(ce.getProvisional())) {
                    ce.setDestino(destinoPedido(r.destino()));
                }
            }
            for (EquipoEntity equipo : equiposDeLaMarca(estacion, conjunto, elemento, r.equipoId(), r.subsistemaId(),
                    r.parte(), disciplina, estricto, anteriores)) {
                Marca m = new Marca(conjunto, elemento, null, equipo, false, null, false, List.of(),
                        estado(r.estado(), disciplina), true);
                // Lo escribió en «Otro»: se trabajó, aunque el mismo elemento venga también solo calificado.
                marcas.merge(m.clave(), m, (antes, ahora) -> antes.intervenido() ? antes : ahora);
            }
        }
        List<Marca> resultado = new ArrayList<>(marcas.values());
        exigirEstadoEnTodas(resultado, disciplina);
        // Solo con un cliente que conoce la regla (V68): los anteriores mandan únicamente lo marcado.
        if (marcados != null && marcados.stream().anyMatch(r -> r != null && r.intervenido() != null)) {
            revisarQueEstenTodos(resultado, disciplina, anteriores, estricto);
        }
        return resultado;
    }

    /**
     * El estado va en todos los elementos vigentes del conjunto, se hayan intervenido o no (V68). Se revisa por grupo:
     * un conjunto en un equipo, o en una línea si es por par (aunque solo se haya trabajado en la bomba). Desde el móvil solo se avisa en el log: el catálogo del
     * teléfono puede ser más viejo que el del servidor. Al editar es un 400, salvo en un grupo que la visita ya tenía:
     * ahí solo se exige lo que ya estaba calificado (las visitas viejas no calificaban lo demás).
     */
    private void revisarQueEstenTodos(List<Marca> marcas, DisciplinaEntity disciplina,
            List<EjecucionElementoEntity> anteriores, boolean estricto) {
        if (!Boolean.TRUE.equals(disciplina.getUsaEstado()) || marcas.stream().noneMatch(m -> m.estado() != null)) {
            return;
        }
        Map<String, List<Marca>> grupos = marcas.stream().filter(m -> m.conjunto() != null)
                .collect(Collectors.groupingBy(MarcasDeVisita::grupo, LinkedHashMap::new, Collectors.toList()));
        List<String> faltan = new ArrayList<>();
        grupos.forEach((clave, suyas) -> {
            Set<Long> estan = suyas.stream().map(m -> m.elemento().getId()).collect(Collectors.toSet());
            List<Marca> antes = anteriores.stream().map(Marca::de)
                    .filter(a -> a.conjunto() != null && grupo(a).equals(clave)).toList();
            Set<Long> calificadosAntes = antes.stream().filter(a -> a.estado() != null).map(a -> a.elemento().getId())
                    .collect(Collectors.toSet());
            ConjuntoEntity conjunto = suyas.get(0).conjunto();
            String noSePide = destinoQueNoSePide(conjunto, suyas);
            elementosQueSePiden(conjunto, suyas).stream()
                    .filter(e -> noSePide == null || !noSePide.equals(e.destino()))
                    // Lo que tiene su propio paso (la alineación láser) se registra con sus medidas, no con un estado.
                    .filter(e -> !Boolean.TRUE.equals(e.pasoPropio()))
                    .filter(e -> !estan.contains(e.id()) && (antes.isEmpty() || calificadosAntes.contains(e.id())))
                    .forEach(e -> faltan.add(conjunto.getNombre() + " › " + e.nombre()));
        });
        if (faltan.isEmpty()) {
            return;
        }
        String texto = faltan.stream().distinct().sorted().collect(Collectors.joining(", "));
        if (estricto) {
            throw new BadRequestException("Falta el estado (Bueno, Regular o Malo) de: " + texto);
        }
        log.warn("Visita de {} sin el estado de todos los elementos: {}", disciplina.getCodigo(), texto);
    }

    /**
     * Los elementos del conjunto que se le preguntan a los equipos de la marca (V74, paraEquipo): los propios o los componentes
     * del tipo de cada uno (en una línea, los del motor y los de la bomba), sin repetir. Sin equipos, los propios.
     */
    private List<ElementoDeConjuntoResponse> elementosQueSePiden(ConjuntoEntity conjunto, List<Marca> suyas) {
        List<EquipoEntity> equipos = suyas.stream().map(Marca::equipo).filter(java.util.Objects::nonNull).distinct().toList();
        if (equipos.isEmpty()) {
            return catalogoElementos.elementosDe(conjunto.getId());
        }
        List<ElementoDeConjuntoResponse> delConjunto = catalogoElementos
                .elementosPorConjunto(List.of(conjunto.getId()), true).getOrDefault(conjunto.getId(), List.of());
        Map<Long, ElementoDeConjuntoResponse> union = new LinkedHashMap<>();
        equipos.forEach(eq -> CatalogoElementos.paraEquipo(delConjunto, Boolean.TRUE.equals(conjunto.getEsPar()), eq)
                .forEach(e -> union.putIfAbsent(e.id(), e)));
        return new ArrayList<>(union.values());
    }

    /**
     * En un par donde solo se trabajó en una parte («solo la bomba»), lo propio de la otra no se pide (QA 2026-12-21:
     * no obligar a calificar el devanado del motor si no se tocó). Devuelve el destino que no se exige (MOTOR o BOMBA),
     * o null si se trabajó en los dos o no es un par.
     */
    private static String destinoQueNoSePide(ConjuntoEntity conjunto, List<Marca> suyas) {
        if (!Boolean.TRUE.equals(conjunto.getEsPar())) {
            return null;
        }
        Set<String> roles = suyas.stream().filter(m -> m.intervenido() && m.equipo() != null && m.equipo().esDelPar())
                .map(m -> m.equipo().getRolPar()).collect(Collectors.toSet());
        if (roles.equals(Set.of(EquipoEntity.ROL_BOMBA))) {
            return ConjuntoElementoEntity.DESTINO_MOTOR;
        }
        if (roles.equals(Set.of(EquipoEntity.ROL_MOTOR))) {
            return ConjuntoElementoEntity.DESTINO_BOMBA;
        }
        return null;
    }

    /** El conjunto en un equipo; en un par, en su línea (el motor y la bomba son un solo grupo). */
    private static String grupo(Marca m) {
        EquipoEntity e = m.equipo();
        boolean porLinea = Boolean.TRUE.equals(m.conjunto().getEsPar()) && e != null && e.getSubsistema() != null;
        return m.conjunto().getId() + ":" + (porLinea ? "L" + e.getSubsistema().getId() : "E" + (e != null ? e.getId() : 0));
    }

    private static boolean esDeLosDos(String destino) {
        return destino == null || ConjuntoElementoEntity.DESTINO_AMBOS.equals(destino);
    }

    /** Cliente que no dice si se intervino: lo guardado para ese elemento; si es nuevo, se intervino. */
    private static boolean intervenidoAntes(Marca m, List<EjecucionElementoEntity> anteriores) {
        return anteriores.stream().map(Marca::de).filter(a -> a.clave().equals(m.clave())).findFirst()
                .map(Marca::intervenido).orElse(true);
    }

    /**
     * A qué equipos va una marca. En un conjunto por par la reparte {@link CatalogoEquipos#paraPar} según el destino
     * del elemento: desde el móvil siempre, y al editar cuando el cliente manda la línea (la web corrige fila por
     * fila, con el equipo de cada una, y no se vuelve a repartir). Si el operario dijo en qué parte trabajó (MOTOR o
     * BOMBA), lo que es de los dos va solo a ese; lo propio del otro equipo, que solo se califica, va al suyo. Fuera de un par, un solo equipo (o ninguno).
     */
    private List<EquipoEntity> equiposDeLaMarca(EstacionEntity estacion, ConjuntoEntity conjunto, ElementoEntity elemento,
            Long equipoId, Long subsistemaId, String parte, DisciplinaEntity disciplina, boolean estricto,
            List<EjecucionElementoEntity> anteriores) {
        if (conjunto != null && Boolean.TRUE.equals(conjunto.getEsPar()) && (subsistemaId != null || !estricto)) {
            // Las filas de un tipo (V74) llevan el destino del rol del tipo; la del elemento propio, el suyo.
            String destino = conjuntoElementoRepository.paraEquipo(conjunto.getId(), elemento.getId(), null)
                    .map(ConjuntoElementoEntity::getDestino).orElse(null);
            if (esDeLosDos(destino)) {
                destino = destinoPedido(parte);
            }
            List<EquipoEntity> equipos = catalogoEquipos.paraPar(estacion, conjunto, equipoId, subsistemaId, destino, disciplina, estricto);
            if (equipos.size() < 2) {
                return equipos;
            }
            // Lo de los dos que el tipo de uno ya trae con su nombre va solo al otro; lo que la visita ya tenía se queda.
            List<EquipoEntity> loLlevan = catalogoElementos.losQueLoLlevan(conjunto, elemento, equipos);
            return equipos.stream().filter(e -> loLlevan.contains(e) || anteriores.stream().anyMatch(a ->
                    a.getEquipo() != null && a.getEquipo().getId().equals(e.getId())
                            && a.getElemento().getId().equals(elemento.getId())
                            && a.getConjunto() != null && a.getConjunto().getId().equals(conjunto.getId()))).toList();
        }
        return java.util.Collections.singletonList(
                catalogoEquipos.paraMarca(estacion, conjunto, equipoId, disciplina, estricto));
    }

    /**
     * A qué componente del tipo de cada equipo corresponde lo escrito en «Otro»; vacío si no es de ninguno. En un par con
     * «Los dos» tiene que serlo de los dos: si no, sigue el camino de siempre.
     */
    private Map<EquipoEntity, ElementoEntity> componentesDelTipo(EstacionEntity estacion, ConjuntoEntity conjunto, String texto,
            ElementoOtroRequest r, DisciplinaEntity disciplina) {
        if (conjunto == null) {
            return Map.of();
        }
        String destino = destinoPedido(r.destino() != null ? r.destino() : r.parte());
        List<EquipoEntity> equipos = Boolean.TRUE.equals(conjunto.getEsPar())
                ? catalogoEquipos.paraPar(estacion, conjunto, r.equipoId(), r.subsistemaId(), destino, disciplina, false)
                : java.util.Collections.singletonList(catalogoEquipos.paraMarca(estacion, conjunto, r.equipoId(), disciplina, false));
        Map<EquipoEntity, ElementoEntity> encontrados = new java.util.IdentityHashMap<>();
        equipos.stream().filter(Objects::nonNull).forEach(e -> catalogoElementos.componenteDelTipo(conjunto, e, texto)
                .ifPresent(c -> encontrados.put(e, c)));
        return encontrados.size() == equipos.size() ? encontrados : Map.of();
    }

    /** MOTOR, BOMBA o AMBOS; cualquier otra cosa (o nada) = AMBOS. */
    static String destinoPedido(String destino) {
        String d = destino == null ? null : destino.trim().toUpperCase(java.util.Locale.ROOT);
        return d != null && ConjuntoElementoEntity.DESTINOS.contains(d) ? d : ConjuntoElementoEntity.DESTINO_AMBOS;
    }

    /** La marca con el estado que ya tenía guardado ese elemento (mismo conjunto, equipo y elemento), si tenía. */
    private static Marca conEstadoAnterior(Marca m, List<EjecucionElementoEntity> anteriores) {
        return anteriores.stream()
                .filter(a -> a.getEstado() != null && Marca.de(a).clave().equals(m.clave()))
                .findFirst()
                .map(a -> new Marca(m.conjunto(), m.elemento(), m.detalle(), m.equipo(), m.conHallazgo(),
                        m.hallazgoDetalle(), m.critico(), m.medidas(), a.getEstado(), m.intervenido()))
                .orElse(m);
    }

    /**
     * El estado de un elemento (V61): BUENO, REGULAR o MALO; cualquier otro valor cuenta como no dicho. Solo en
     * disciplinas con usaEstado: en las demás se ignora.
     */
    static String estado(String pedido, DisciplinaEntity disciplina) {
        if (!Boolean.TRUE.equals(disciplina.getUsaEstado()) || pedido == null) {
            return null;
        }
        String e = pedido.trim().toUpperCase(java.util.Locale.ROOT);
        return EjecucionElementoEntity.ESTADOS.contains(e) ? e : null;
    }

    /**
     * Todo o nada: si un elemento de la visita dice cómo quedó, todos deben decirlo. Ninguno es válido (móviles
     * anteriores a V61, «No reportar»). Los elementos «sin conjunto» de visitas viejas no cuentan. Es un 400 también
     * desde el móvil: un registro a medias no lo produce ninguna versión. Lo que tiene su propio paso (la alineación
     * láser) no cuenta: se registra con sus medidas y el móvil no le pide estado (revisión 2026-12-22: con estado
     * exigido, toda visita con «Sí» en la alineación quedaba rechazada para siempre).
     */
    void exigirEstadoEnTodas(List<Marca> marcas, DisciplinaEntity disciplina) {
        if (!Boolean.TRUE.equals(disciplina.getUsaEstado())) {
            return;
        }
        List<Marca> conConjunto = marcas.stream().filter(m -> m.conjunto() != null && !tienePasoPropio(m)).toList();
        if (conConjunto.stream().noneMatch(m -> m.estado() != null)) {
            return;
        }
        List<String> faltan = conConjunto.stream().filter(m -> m.estado() == null)
                .map(m -> m.conjunto().getNombre() + " › " + m.elemento().getNombre())
                .sorted().toList();
        if (!faltan.isEmpty()) {
            throw new BadRequestException("Falta el estado (Bueno, Regular o Malo) de: " + String.join(", ", faltan));
        }
    }

    private boolean tienePasoPropio(Marca m) {
        return conjuntoElementoRepository.paraEquipo(m.conjunto().getId(), m.elemento().getId(), m.equipo())
                .map(ce -> Boolean.TRUE.equals(ce.getPasoPropio())).orElse(false);
    }

    /**
     * Lo medido en un elemento marcado (D13), normalizado. Solo valen las medidas de ese elemento en ese conjunto
     * (también una quitada después: se midió cuando valía). Desde el móvil una que no es del elemento o no cuadra
     * con su tipo se descarta con un aviso en el log; al editar es un 400. Fuera de rango se guarda (solo avisa). Vacío = no se midió.
     */
    private List<Medido> medidasDeLaMarca(List<MedidaValorRequest> pedidas, ConjuntoEntity conjunto,
            ElementoEntity elemento, boolean estricto) {
        if (pedidas == null || pedidas.isEmpty()) {
            return List.of();
        }
        if (conjunto == null) {
            if (estricto) {
                throw new BadRequestException("\"" + elemento.getNombre() + "\" sin conjunto no lleva medidas");
            }
            log.warn("Medidas de {} ignoradas: quedó sin conjunto", elemento.getNombre());
            return List.of();
        }
        // Las de cualquier fila del elemento en el conjunto: la propia o la del tipo de equipo (V74).
        Map<Long, MedidaEntity> suyas = conjuntoElementoRepository
                .findAllByConjunto_IdAndElemento_Id(conjunto.getId(), elemento.getId()).stream()
                .flatMap(ce -> catalogoMedidas.delConjuntoElemento(ce.getId()).stream())
                .collect(Collectors.toMap(MedidaEntity::getId, Function.identity(), (a, b) -> a));
        Map<Long, Medido> medidas = new LinkedHashMap<>();
        for (MedidaValorRequest p : pedidas) {
            if (p == null) {
                continue;
            }
            MedidaEntity medida = p.medidaId() == null ? null : suyas.get(p.medidaId());
            if (medida == null) {
                if (estricto) {
                    throw new BadRequestException("La medida " + p.medidaId() + " no es de \"" + elemento.getNombre()
                            + "\" en \"" + conjunto.getNombre() + "\"");
                }
                log.warn("Medida {} ignorada: no es de {} en {}", p.medidaId(), elemento.getNombre(), conjunto.getNombre());
                continue;
            }
            String valor;
            try {
                valor = CatalogoMedidas.normalizar(medida, p.valor());
            } catch (IllegalArgumentException e) {
                if (estricto) {
                    throw new BadRequestException(e.getMessage());
                }
                log.warn("Medida descartada en {} › {}: {}", conjunto.getNombre(), elemento.getNombre(), e.getMessage());
                continue;
            }
            if (valor == null) {
                medidas.remove(medida.getId());
            } else {
                medidas.put(medida.getId(), new Medido(medida, valor)); // repetida: vale la última
            }
        }
        return List.copyOf(medidas.values());
    }

    /** El conjunto de un elemento marcado (ver {@link #deLaVisita}); null = "sin conjunto". */
    private ConjuntoEntity conjuntoDeLaMarca(Long conjuntoId, Set<ConjuntoEntity> conjuntos,
            DisciplinaEntity disciplina, boolean estricto) {
        ConjuntoEntity conjunto = conjuntoId == null ? null
                : conjuntos.stream().filter(c -> c.getId().equals(conjuntoId)).findFirst()
                        .orElseGet(() -> conjuntoRepository.findById(conjuntoId)
                                .filter(c -> c.getDisciplina().getId().equals(disciplina.getId()))
                                .orElse(null));
        if (estricto) {
            if (conjunto == null) {
                throw new BadRequestException("conjunto inválido para disciplina " + disciplina.getCodigo()
                        + ": id=" + conjuntoId);
            }
            if (!conjuntos.contains(conjunto)) {
                throw new BadRequestException("Para marcar sus elementos hay que marcar el conjunto \""
                        + conjunto.getNombre() + "\"");
            }
        } else if (conjunto != null) {
            conjuntos.add(conjunto);
        } else if (conjuntoId != null) {
            log.warn("Conjunto {} ignorado: no existe o no es de {}", conjuntoId, disciplina.getCodigo());
        }
        return conjunto;
    }

    /**
     * Deja en la visita exactamente {@code marcas}. Cambia la misma lista (no la reemplaza) y conserva
     * las filas que siguen: borrar y volver a insertar la misma fila chocaría con el índice único,
     * porque Hibernate inserta antes de borrar.
     */
    static void aplicar(EjecucionEntity entity, List<Marca> marcas) {
        Map<String, Marca> deseadas = new LinkedHashMap<>();
        marcas.forEach(m -> deseadas.put(m.clave(), m));
        List<EjecucionElementoEntity> filas = entity.getElementos();
        filas.removeIf(f -> !deseadas.containsKey(Marca.de(f).clave()));
        for (EjecucionElementoEntity f : filas) {
            Marca m = deseadas.remove(Marca.de(f).clave());
            f.setDetalle(m.detalle());
            f.setConHallazgo(m.conHallazgo());
            f.setHallazgoDetalle(m.hallazgoDetalle());
            f.setCritico(m.critico());
            f.setEstado(m.estado());
            f.setIntervenido(m.intervenido());
            aplicarMedidas(f, m.medidas());
        }
        deseadas.values().forEach(m -> {
            EjecucionElementoEntity nueva = EjecucionElementoEntity.builder()
                    .ejecucion(entity)
                    .conjunto(m.conjunto())
                    .elemento(m.elemento())
                    .detalle(m.detalle())
                    .equipo(m.equipo())
                    .conHallazgo(m.conHallazgo())
                    .hallazgoDetalle(m.hallazgoDetalle())
                    .critico(m.critico())
                    .estado(m.estado())
                    .intervenido(m.intervenido())
                    .build();
            aplicarMedidas(nueva, m.medidas());
            filas.add(nueva);
        });
    }

    /**
     * Deja en el elemento exactamente esas medidas. Como con las marcas, cambia la lista y conserva las filas que
     * siguen (el índice único por elemento y medida chocaría si se borra e inserta la misma).
     */
    private static void aplicarMedidas(EjecucionElementoEntity fila, List<Medido> medidas) {
        Map<Long, Medido> deseadas = new LinkedHashMap<>();
        medidas.forEach(x -> deseadas.put(x.medida().getId(), x));
        List<EjecucionMedidaEntity> actuales = fila.getMedidas();
        actuales.removeIf(a -> !deseadas.containsKey(a.getMedida().getId()));
        for (EjecucionMedidaEntity a : actuales) {
            a.setValor(deseadas.remove(a.getMedida().getId()).valor());
            if (a.getGrupo() == null) {
                a.setGrupo(a.getMedida().getGrupo()); // filas anteriores a V61: el grupo como está hoy
            }
        }
        deseadas.values().forEach(x -> actuales.add(EjecucionMedidaEntity.builder()
                .ejecucionElemento(fila)
                .medida(x.medida())
                .nombre(x.medida().getNombre())
                .unidad(x.medida().getUnidad())
                .grupo(x.medida().getGrupo())
                .valor(x.valor())
                .build()));
    }

    /** "Transformador › Estado físico: con óxido, Motores › Motor 3 › Breaker" para el historial; null si no hay ninguno. */
    static String describir(List<Marca> marcas) {
        return marcas.isEmpty() ? null : marcas.stream()
                .map(m -> (m.conjunto() != null ? m.conjunto().getNombre() + " › " : "")
                        + (m.equipo() != null && (m.conjunto() == null || !m.equipo().getNombre().equals(m.conjunto().getNombre()))
                                ? m.equipo().getNombre() + " › " : "")
                        + m.elemento().getNombre()
                        + (m.detalle() != null ? ": " + m.detalle() : "")
                        + (m.conHallazgo() ? " (hallazgo" + (m.hallazgoDetalle() != null ? ": " + m.hallazgoDetalle() : "") + ")" : "")
                        + (m.critico() ? " (crítico)" : "")
                        + (m.estado() != null ? " (" + estadoLegible(m.estado()) + ")" : "")
                        + (m.intervenido() ? "" : " (solo revisado)")
                        + (m.medidas().isEmpty() ? "" : " [" + FormatoMedidas.deCatalogo(m.medidas().stream()
                                .map(x -> Map.entry(x.medida(), x.valor())).toList()) + "]"))
                .sorted()
                .collect(Collectors.joining(", "));
    }

    /** BUENO → Bueno. */
    static String estadoLegible(String estado) {
        return estado == null ? null : estado.charAt(0) + estado.substring(1).toLowerCase(java.util.Locale.ROOT);
    }

    private static List<Long> idsSinNulos(List<Long> ids) {
        return ids == null ? List.of() : ids.stream().filter(Objects::nonNull).distinct().toList();
    }

    private static <T> Set<T> deLaDisciplina(List<Long> ids, List<T> encontrados, Function<T, Long> id,
            java.util.function.Predicate<T> esDeLaDisciplina, String tipo, DisciplinaEntity disciplina,
            boolean estricto) {
        Set<T> validos = encontrados.stream().filter(esDeLaDisciplina).collect(Collectors.toCollection(HashSet::new));
        if (estricto) {
            Set<Long> aceptados = validos.stream().map(id).collect(Collectors.toSet());
            idsSinNulos(ids).stream().filter(i -> !aceptados.contains(i)).findFirst().ifPresent(i -> {
                throw new BadRequestException(tipo + " inválido para disciplina " + disciplina.getCodigo() + ": id=" + i);
            });
        }
        return validos;
    }
}
