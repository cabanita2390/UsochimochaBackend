package com.app.usochicamochabackend.substation.application.service;

import com.app.usochicamochabackend.exception.BadRequestException;
import com.app.usochicamochabackend.substation.application.dto.LecturaHorasRequest;
import com.app.usochicamochabackend.substation.application.dto.RepuestoVisitaRequest;
import com.app.usochicamochabackend.substation.infrastructure.entity.ConjuntoElementoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.ConjuntoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.DisciplinaEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.EjecucionEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.EjecucionRepuestoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.ElementoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.EquipoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.LecturaHorasEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.RepuestoEntity;
import com.app.usochicamochabackend.substation.infrastructure.repository.ConjuntoElementoRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.ConjuntoRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.ElementoRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.EquipoRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.LecturaHorasRepository;
import com.app.usochicamochabackend.substation.infrastructure.repository.RepuestoRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Lo que la visita aporta a la hoja de vida (V55): repuestos cambiados y horas de funcionamiento.
 * <ul>
 *   <li>Registro desde el móvil ({@code estricto = false}): nada se rechaza (pudo registrarse sin señal
 *   con un catálogo viejo). Lo que no cuadra se ignora con un aviso en el log.</li>
 *   <li>Edición ({@code estricto = true}): lo que no cuadra es un 400.</li>
 * </ul>
 * El próximo cambio se calcula aquí y se guarda: si después cambia la vida útil, el historial no cambia.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class HojaVidaVisita {

    private final ElementoRepository elementoRepository;
    private final ConjuntoRepository conjuntoRepository;
    private final ConjuntoElementoRepository conjuntoElementoRepository;
    private final RepuestoRepository repuestoRepository;
    private final EquipoRepository equipoRepository;
    private final LecturaHorasRepository lecturaHorasRepository;
    private final CatalogoElementos catalogoElementos;
    private final CatalogoRepuestos catalogoRepuestos;
    private final CatalogoEquipos catalogoEquipos;

    /**
     * Deja en la visita exactamente esas lecturas de horas (una por equipo; si se repite, vale la última).
     * Actualiza en el sitio las que siguen: borrar y volver a insertar la misma (visita, equipo) chocaría
     * con su llave única, porque Hibernate inserta antes de borrar.
     */
    public void aplicarLecturas(EjecucionEntity visita, List<LecturaHorasRequest> lecturas, boolean estricto) {
        Map<Long, Integer> deseadas = new LinkedHashMap<>();
        Map<Long, EquipoEntity> equipos = new LinkedHashMap<>();
        for (LecturaHorasRequest r : lecturas == null ? List.<LecturaHorasRequest>of() : lecturas) {
            if (r == null || r.equipoId() == null || r.horas() == null) {
                continue;
            }
            if (r.horas() < 0) {
                rechazar(estricto, "Las horas no pueden ser negativas");
                continue;
            }
            EquipoEntity equipo = equipoRepository.findById(r.equipoId())
                    .filter(e -> e.getEstacion().getId().equals(visita.getEstacion().getId()))
                    .map(catalogoEquipos::equipoDeHoras) // la bomba de un par lleva las horas de su motor (D25)
                    .orElse(null);
            if (equipo == null) {
                rechazar(estricto, "El equipo " + r.equipoId() + " no es de " + visita.getEstacion().getNombre());
                continue;
            }
            // El horómetro es del equipo: lo lleva si alguno de sus conjuntos lo pide (D10, un motor compartido).
            if (!equipo.llevaHoras()) {
                rechazar(estricto, "«" + equipo.getNombre() + "» no tiene horómetro: ninguno de sus conjuntos registra horas");
                continue;
            }
            deseadas.put(equipo.getId(), r.horas());
            equipos.put(equipo.getId(), equipo);
        }

        List<LecturaHorasEntity> filas = visita.getLecturasHoras();
        filas.removeIf(f -> !deseadas.containsKey(f.getEquipo().getId()));
        for (LecturaHorasEntity f : filas) {
            f.setHoras(deseadas.remove(f.getEquipo().getId()));
            f.setFecha(visita.getFecha());
            f.setSospechosa(esSospechosa(f.getEquipo(), f.getHoras(), visita));
        }
        deseadas.forEach((equipoId, horas) -> filas.add(LecturaHorasEntity.builder()
                .ejecucion(visita)
                .equipo(equipos.get(equipoId))
                .horas(horas)
                .fecha(visita.getFecha())
                .sospechosa(esSospechosa(equipos.get(equipoId), horas, visita))
                .build()));
    }

    /**
     * Unas horas que no cuadran con la lectura inmediatamente anterior a esta visita: se guardan pero quedan
     * marcadas. No cuadran si son menores (el horómetro no se devuelve) o si suben más de 24 por cada día que
     * pasó (mínimo un día), la misma regla con la que el celular pide «¿Seguro?»: el operario las confirmó, pero
     * conviene revisarlas. Se compara con la anterior en el tiempo (no con la última del equipo): al editar una
     * visita vieja, una lectura posterior (aunque sea del mismo día) no la vuelve sospechosa.
     */
    private boolean esSospechosa(EquipoEntity equipo, Integer horas, EjecucionEntity visita) {
        return lecturaHorasRepository.anteriorA(equipo.getId(), visita.getFecha(), visita.getId())
                .map(anterior -> noCuadran(anterior.getHoras(), anterior.getFecha(), horas, visita.getFecha()))
                .orElse(false);
    }

    static boolean noCuadran(int horasAntes, LocalDate fechaAntes, int horas, LocalDate fecha) {
        if (horas < horasAntes) {
            return true;
        }
        long dias = Math.max(1, ChronoUnit.DAYS.between(fechaAntes, fecha));
        return horas - horasAntes > dias * 24;
    }

    /**
     * Deja en la visita exactamente esos repuestos. Se aplica después de las lecturas: el próximo cambio
     * por horas parte de la lectura de esta visita (o de la última conocida del equipo).
     */
    public void aplicarRepuestos(EjecucionEntity visita, List<RepuestoVisitaRequest> repuestos, boolean estricto) {
        DisciplinaEntity disciplina = visita.getDisciplina();
        List<EjecucionRepuestoEntity> nuevos = new ArrayList<>();
        for (RepuestoVisitaRequest r : repuestos == null ? List.<RepuestoVisitaRequest>of() : repuestos) {
            if (r == null) {
                continue;
            }
            EjecucionRepuestoEntity fila = filaDe(visita, disciplina, r, estricto);
            if (fila != null) {
                nuevos.add(fila);
            }
        }
        visita.getRepuestos().clear();
        visita.getRepuestos().addAll(nuevos);
    }

    private EjecucionRepuestoEntity filaDe(EjecucionEntity visita, DisciplinaEntity disciplina, RepuestoVisitaRequest r,
            boolean estricto) {
        ElementoEntity elemento = r.elementoId() == null ? null : elementoRepository.findById(r.elementoId())
                .filter(e -> e.getDisciplina().getId().equals(disciplina.getId()))
                .orElse(null);
        ConjuntoEntity conjunto = r.conjuntoId() == null ? null : conjuntoRepository.findById(r.conjuntoId())
                .filter(c -> c.getDisciplina().getId().equals(disciplina.getId()))
                .orElse(null);
        if (elemento == null || conjunto == null) {
            rechazar(estricto, "Repuesto con un elemento o conjunto que no es de " + disciplina.getCodigo());
            return null;
        }
        BigDecimal cantidad = r.cantidad();
        if (cantidad == null || cantidad.signum() <= 0) {
            if (estricto) {
                throw new BadRequestException("La cantidad de «" + elemento.getNombre() + "» debe ser mayor que cero");
            }
            cantidad = BigDecimal.ONE;
        }
        EquipoEntity equipo = Boolean.TRUE.equals(conjunto.getEsPar())
                // En un par el repuesto va al motor o a la bomba según el destino del elemento (D24).
                ? catalogoEquipos.paraRepuestoEnPar(visita.getEstacion(), conjunto, r.equipoId(), r.subsistemaId(),
                        conjuntoElementoRepository.findByConjunto_IdAndElemento_Id(conjunto.getId(), elemento.getId())
                                .map(ConjuntoElementoEntity::getDestino).orElse(null),
                        disciplina, estricto)
                : catalogoEquipos.paraMarca(visita.getEstacion(), conjunto, r.equipoId(), disciplina, estricto);

        // El repuesto: botón del catálogo, «Cambio total» u «Otro».
        RepuestoEntity repuesto = null;
        String nombre;
        boolean completo = Boolean.TRUE.equals(r.elementoCompleto());
        String otro = SubstationService.textoCorto(r.repuestoOtro(), CatalogoRepuestos.LARGO_NOMBRE);
        if (r.repuestoId() != null) {
            repuesto = repuestoRepository.findById(r.repuestoId())
                    // Uno del elemento en ese conjunto o de su lista (V61).
                    .filter(x -> conjuntoElementoRepository.findByConjunto_IdAndElemento_Id(conjunto.getId(), elemento.getId())
                            .map(ce -> CatalogoRepuestos.sirveEn(x, ce)).orElse(false))
                    .orElse(null);
            if (repuesto == null) {
                rechazar(estricto, "El repuesto " + r.repuestoId() + " no es de «" + elemento.getNombre() + "»");
                if (otro == null && !completo) {
                    return null;
                }
            }
        }
        if (repuesto == null && otro != null) {
            repuesto = catalogoRepuestos.porNombre(conjuntoElemento(conjunto, elemento), otro);
        }
        if (repuesto != null) {
            completo = false;
            nombre = repuesto.getNombre();
        } else if (completo) {
            nombre = elemento.getNombre();
        } else {
            rechazar(estricto, "Falta qué repuesto se cambió en «" + elemento.getNombre() + "»");
            return null;
        }

        Integer horasBase = catalogoEquipos.horasEnLaVisita(visita, equipo);
        // Cada cuánto se cambia: el repuesto del catálogo, o el elemento entero si fue «Cambio total» (V58).
        CatalogoRepuestos.Vida vida = repuesto != null
                ? new CatalogoRepuestos.Vida(repuesto.getVidaUtilMeses(), repuesto.getVidaUtilHoras())
                : conjuntoElementoRepository.findByConjunto_IdAndElemento_Id(conjunto.getId(), elemento.getId())
                        .map(ce -> new CatalogoRepuestos.Vida(ce.getVidaUtilMeses(), ce.getVidaUtilHoras()))
                        .orElse(CatalogoRepuestos.Vida.NINGUNA);
        return EjecucionRepuestoEntity.builder()
                .ejecucion(visita)
                .equipo(equipo)
                .conjunto(conjunto)
                .elemento(elemento)
                .elementoCompleto(completo)
                .repuesto(repuesto)
                .repuestoNombre(nombre)
                .cantidad(cantidad)
                .unidad(repuesto != null ? repuesto.getUnidad() : RepuestoEntity.UNIDAD_POR_DEFECTO)
                .proximoCambioFecha(CatalogoRepuestos.proximoCambioFecha(vida, visita.getFecha()))
                .proximoCambioHoras(CatalogoRepuestos.proximoCambioHoras(vida, horasBase))
                .build();
    }

    /** Al cambiar la fecha de la visita sin tocar sus repuestos: el próximo cambio por fecha se corre. */
    public void recalcularProximos(EjecucionEntity visita) {
        for (EjecucionRepuestoEntity r : visita.getRepuestos()) {
            r.setProximoCambioFecha(CatalogoRepuestos.proximoCambioFecha(catalogoRepuestos.vidaDe(r), visita.getFecha()));
        }
    }

    /** El elemento dentro de su conjunto; si no está (catálogo viejo en el teléfono), se agrega por revisar. */
    private ConjuntoElementoEntity conjuntoElemento(ConjuntoEntity conjunto, ElementoEntity elemento) {
        return conjuntoElementoRepository.findByConjunto_IdAndElemento_Id(conjunto.getId(), elemento.getId())
                .orElseGet(() -> catalogoElementos.agregarAConjunto(conjunto, elemento, true));
    }

    /** «Motor eléctrico 3 › Borneras de potencia: Terminal de ojo 4/0 (1 unidad)» para el historial. */
    public static String describirRepuestos(List<EjecucionRepuestoEntity> repuestos) {
        return repuestos.isEmpty() ? null : repuestos.stream()
                .map(r -> (r.getEquipo() != null ? r.getEquipo().getNombre() + " › " : "")
                        + r.getElemento().getNombre() + ": " + nombreRepuesto(r)
                        + " (" + cantidadTexto(r.getCantidad(), r.getUnidad()) + ")")
                .sorted()
                .collect(Collectors.joining(", "));
    }

    /** «Motor eléctrico 3: 1240 h» para el historial. */
    public static String describirLecturas(List<LecturaHorasEntity> lecturas) {
        return lecturas.isEmpty() ? null : lecturas.stream()
                .map(l -> l.getEquipo().getNombre() + ": " + l.getHoras() + " h")
                .sorted()
                .collect(Collectors.joining(", "));
    }

    /**
     * Lo que se cambió, para mostrarlo al lado del elemento: el repuesto, o «Cambio total» (con un cambio total el
     * nombre guardado es el del elemento mismo, y repetirlo decía «Borneras de potencia: Borneras de potencia»).
     */
    public static String nombreRepuesto(EjecucionRepuestoEntity r) {
        return Boolean.TRUE.equals(r.getElementoCompleto()) ? "Cambio total" : r.getRepuestoNombre();
    }

    /** Lo medido en un elemento marcado (D13), para leerlo; null si no se midió nada. Ver {@link FormatoMedidas}. */
    public static String medidasTexto(com.app.usochicamochabackend.substation.infrastructure.entity.EjecucionElementoEntity m) {
        return FormatoMedidas.deGuardadas(m.getMedidas());
    }

    /** En una lista sin columna de elemento: «Terminal de ojo 4/0», o «Borneras de potencia (cambio total)». */
    public static String etiquetaRepuesto(EjecucionRepuestoEntity r) {
        return Boolean.TRUE.equals(r.getElementoCompleto()) ? r.getElemento().getNombre() + " (cambio total)" : r.getRepuestoNombre();
    }

    /** Para avisos sueltos (sin columna de elemento): «Terminal de ojo 4/0» (Borneras) o «Borneras» completo. */
    public static String queSeCambio(EjecucionRepuestoEntity r) {
        return Boolean.TRUE.equals(r.getElementoCompleto()) ? "«" + r.getElemento().getNombre() + "» completo"
                : "«" + r.getRepuestoNombre() + "» (" + r.getElemento().getNombre() + ")";
    }

    /** «1 unidad», «2 unidades», «1,5 kg». */
    public static String cantidadTexto(BigDecimal cantidad, String unidad) {
        String numero = cantidad.stripTrailingZeros().toPlainString().replace('.', ',');
        String u = unidad == null ? RepuestoEntity.UNIDAD_POR_DEFECTO : unidad;
        if (RepuestoEntity.UNIDAD_POR_DEFECTO.equals(u) && cantidad.compareTo(BigDecimal.ONE) != 0) {
            u = "unidades";
        }
        return numero + " " + u;
    }

    private static void rechazar(boolean estricto, String mensaje) {
        if (estricto) {
            throw new BadRequestException(mensaje);
        }
        log.warn("{}: se ignora", mensaje);
    }
}
