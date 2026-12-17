package com.app.usochicamochabackend.substation.application.service;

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
            boolean conHallazgo, String hallazgoDetalle, boolean critico, List<Medido> medidas, String estado) {
        Marca(ConjuntoEntity conjunto, ElementoEntity elemento, String detalle, EquipoEntity equipo) {
            this(conjunto, elemento, detalle, equipo, false, null, false, List.of(), null);
        }

        /** En una visita Conforme no hay problema que señalar (lo crítico, lo medido y el estado se quedan). */
        Marca sinHallazgo() {
            return new Marca(conjunto, elemento, detalle, equipo, false, null, critico, medidas, estado);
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
                    fila.getEstado());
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
                    .findByConjunto_IdAndElemento_Id(conjunto.getId(), elemento.getId()).isEmpty()) {
                throw new BadRequestException("\"" + elemento.getNombre() + "\" no es un elemento de \""
                        + conjunto.getNombre() + "\"");
            }
            boolean conHallazgo = Boolean.TRUE.equals(r.conHallazgo());
            // Pregunta 21: solo cuenta donde la disciplina la hace (Eléctrico no la ve).
            boolean critico = Boolean.TRUE.equals(disciplina.getUsaCriticos()) && Boolean.TRUE.equals(r.critico());
            List<Medido> medidas = medidasDeLaMarca(r.medidas(), conjunto, elemento, estricto);
            // En un par la misma marca va al motor, a la bomba o a los dos, con todo lo suyo.
            for (EquipoEntity equipo : equiposDeLaMarca(estacion, conjunto, elemento, r.equipoId(), r.subsistemaId(),
                    disciplina, estricto)) {
                Marca m = new Marca(conjunto, elemento, SubstationService.textoCorto(r.detalle(), LARGO_DETALLE), equipo,
                        conHallazgo, conHallazgo ? SubstationService.textoCorto(r.hallazgoDetalle(), LARGO_DETALLE) : null,
                        critico, medidas, estado(r.estado(), disciplina));
                if (m.estado() == null && r.estado() == null) {
                    m = conEstadoAnterior(m, anteriores); // un cliente que no conoce el estado no lo borra al editar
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
                    disciplina, estricto)) {
                Marca m = new Marca(conjunto, elemento, null, equipo, false, null, false, List.of(),
                        estado(r.estado(), disciplina));
                marcas.putIfAbsent(m.clave(), m);
            }
        }
        List<Marca> resultado = new ArrayList<>(marcas.values());
        exigirEstadoEnTodas(resultado, disciplina);
        return resultado;
    }

    /**
     * A qué equipos va una marca. En un conjunto por par la reparte {@link CatalogoEquipos#paraPar} según el destino
     * del elemento: desde el móvil siempre, y al editar cuando el cliente manda la línea (la web corrige fila por
     * fila, con el equipo de cada una, y no se vuelve a repartir). Fuera de un par, un solo equipo (o ninguno).
     */
    private List<EquipoEntity> equiposDeLaMarca(EstacionEntity estacion, ConjuntoEntity conjunto, ElementoEntity elemento,
            Long equipoId, Long subsistemaId, DisciplinaEntity disciplina, boolean estricto) {
        if (conjunto != null && Boolean.TRUE.equals(conjunto.getEsPar()) && (subsistemaId != null || !estricto)) {
            String destino = conjuntoElementoRepository.findByConjunto_IdAndElemento_Id(conjunto.getId(), elemento.getId())
                    .map(ConjuntoElementoEntity::getDestino).orElse(null);
            return catalogoEquipos.paraPar(estacion, conjunto, equipoId, subsistemaId, destino, disciplina, estricto);
        }
        return java.util.Collections.singletonList(
                catalogoEquipos.paraMarca(estacion, conjunto, equipoId, disciplina, estricto));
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
                        m.hallazgoDetalle(), m.critico(), m.medidas(), a.getEstado()))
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
     * desde el móvil: un registro a medias no lo produce ninguna versión.
     */
    static void exigirEstadoEnTodas(List<Marca> marcas, DisciplinaEntity disciplina) {
        if (!Boolean.TRUE.equals(disciplina.getUsaEstado())) {
            return;
        }
        List<Marca> conConjunto = marcas.stream().filter(m -> m.conjunto() != null).toList();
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
        Map<Long, MedidaEntity> suyas = conjuntoElementoRepository
                .findByConjunto_IdAndElemento_Id(conjunto.getId(), elemento.getId())
                .map(ce -> catalogoMedidas.delConjuntoElemento(ce.getId()))
                .orElse(List.of()).stream()
                .collect(Collectors.toMap(MedidaEntity::getId, Function.identity()));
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
