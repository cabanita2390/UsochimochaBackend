package com.app.usochicamochabackend.substation.application.service;

import com.app.usochicamochabackend.common.text.ClaveNombre;
import com.app.usochicamochabackend.substation.application.dto.ConjuntoElementosRequest;
import com.app.usochicamochabackend.substation.application.dto.MedidaResponse;
import com.app.usochicamochabackend.substation.infrastructure.entity.ConjuntoElementoEntity;
import com.app.usochicamochabackend.substation.infrastructure.entity.MedidaEntity;
import com.app.usochicamochabackend.substation.infrastructure.repository.MedidaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Lo que se mide al marcar un elemento (V59, D13): la definición (Configuración) y la validación de lo que
 * llega en una visita. Ningún control está escrito en el código: la alineación láser es un elemento con sus
 * medidas, igual que el cordón plomajinado.
 */
@Component
@RequiredArgsConstructor
public class CatalogoMedidas {

    /** «SI» y «NO» son los valores guardados de una medida Sí / No. */
    public static final String SI = "SI";
    public static final String NO = "NO";
    private static final int LARGO_VALOR = 120;

    private final MedidaRepository medidaRepository;

    /** Medidas vigentes de cada elemento-en-conjunto, en su orden. */
    public Map<Long, List<MedidaResponse>> vigentesPorConjuntoElemento(Collection<Long> conjuntoElementoIds) {
        if (conjuntoElementoIds.isEmpty()) {
            return Map.of();
        }
        return medidaRepository.findByConjuntoElemento_IdInOrderByOrdenAscIdAsc(conjuntoElementoIds).stream()
                .filter(MedidaEntity::getStatus)
                .collect(Collectors.groupingBy(m -> m.getConjuntoElemento().getId(),
                        Collectors.mapping(MedidaResponse::fromEntity, Collectors.toList())));
    }

    /** Todas las medidas del elemento-en-conjunto, también las quitadas (una visita sin señal pudo medir una). */
    public List<MedidaEntity> delConjuntoElemento(Long conjuntoElementoId) {
        return medidaRepository.findByConjuntoElemento_IdOrderByOrdenAscIdAsc(conjuntoElementoId);
    }

    /**
     * Deja en el elemento exactamente esas medidas, en ese orden (Configuración). Lo que no venga se quita sin
     * borrarlo (las visitas la siguen mostrando).
     */
    public void guardarMedidas(ConjuntoElementoEntity ce, List<ConjuntoElementosRequest.MedidaItem> items) {
        List<MedidaEntity> actuales = medidaRepository.findByConjuntoElemento_IdOrderByOrdenAscIdAsc(ce.getId());
        Set<Long> quedan = new HashSet<>();
        Set<String> vistos = new HashSet<>();
        int orden = 0;
        for (ConjuntoElementosRequest.MedidaItem item : items) {
            if (item == null) {
                continue;
            }
            String nombre = item.nombre() != null && !item.nombre().isBlank()
                    ? SubstationCatalogAdminService.normalizarNombre(item.nombre()) : null;
            String grupo = item.grupo() != null && !item.grupo().isBlank()
                    ? SubstationCatalogAdminService.normalizarNombre(item.grupo()) : null;
            MedidaEntity m;
            if (item.id() != null) {
                m = actuales.stream().filter(x -> x.getId().equals(item.id())).findFirst()
                        .orElseThrow(() -> error("La medida " + item.id() + " no es de «" + ce.getElemento().getNombre() + "»"));
            } else if (nombre != null) {
                String clave = clave(grupo, nombre);
                m = actuales.stream()
                        .filter(x -> clave(x.getGrupo(), x.getNombre()).equals(clave))
                        .findFirst()
                        .orElseGet(() -> MedidaEntity.builder().conjuntoElemento(ce).build());
            } else {
                throw error("Cada medida necesita id o nombre");
            }
            String nombreFinal = nombre != null ? nombre : m.getNombre();
            if (nombreFinal == null || !vistos.add(clave(grupo, nombreFinal))) {
                continue; // repetida en la lista: cuenta una vez
            }
            // Renombrar una con el nombre de otra del mismo elemento: se avisa (si no, se saltaría como repetida).
            if (item.id() != null && nombre != null) {
                String claveNueva = clave(grupo, nombre);
                MedidaEntity propia = m;
                actuales.stream()
                        .filter(x -> !x.getId().equals(propia.getId()) && x.getStatus()
                                && clave(x.getGrupo(), x.getNombre()).equals(claveNueva))
                        .findFirst()
                        .ifPresent(x -> {
                            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ya hay una medida «" + x.getNombre()
                                    + "»" + (grupo != null ? " en el grupo «" + grupo + "»" : "")
                                    + " en «" + ce.getElemento().getNombre() + "»");
                        });
            }
            String tipo = item.tipo() == null ? null : item.tipo().trim().toUpperCase();
            if (!MedidaEntity.TIPOS.contains(tipo)) {
                throw error("«" + nombreFinal + "»: el tipo debe ser NUMERO, SI_NO u OPCION");
            }
            m.setNombre(nombreFinal);
            m.setGrupo(grupo);
            m.setTipo(tipo);
            m.setUnidad(null);
            m.setMinimo(null);
            m.setMaximo(null);
            m.setEntero(false);
            m.setOpciones(null);
            if (MedidaEntity.NUMERO.equals(tipo)) {
                if (item.minimo() != null && item.maximo() != null && item.minimo().compareTo(item.maximo()) > 0) {
                    throw error("«" + nombreFinal + "»: el mínimo es mayor que el máximo");
                }
                m.setUnidad(item.unidad() == null || item.unidad().isBlank() ? null : item.unidad().trim());
                m.setMinimo(item.minimo());
                m.setMaximo(item.maximo());
                m.setEntero(Boolean.TRUE.equals(item.entero()));
            } else if (MedidaEntity.OPCION.equals(tipo)) {
                m.setOpciones(String.join(MedidaEntity.SEPARADOR, opciones(nombreFinal, item.opciones())));
            }
            m.setOrden(++orden);
            m.setStatus(true);
            quedan.add(medidaRepository.save(m).getId());
        }
        actuales.stream()
                .filter(x -> x.getStatus() && !quedan.contains(x.getId()))
                .forEach(x -> {
                    x.setStatus(false);
                    medidaRepository.save(x);
                });
    }

    /** Grupo y nombre de una medida: el mismo nombre puede ir en dos grupos («Horizontal» antes y después). */
    private static String clave(String grupo, String nombre) {
        return (grupo == null ? "" : ClaveNombre.de(grupo)) + "|" + ClaveNombre.de(nombre);
    }

    /** Opciones normalizadas, sin repetidas (sin mayúsculas ni tildes); al menos dos. */
    private static List<String> opciones(String medida, List<String> pedidas) {
        Set<String> claves = new HashSet<>();
        List<String> lista = new ArrayList<>();
        for (String o : pedidas == null ? List.<String>of() : pedidas) {
            if (o == null || o.isBlank()) {
                continue;
            }
            if (o.contains(MedidaEntity.SEPARADOR)) {
                throw error("«" + medida + "»: una opción no puede llevar «" + MedidaEntity.SEPARADOR + "»");
            }
            String limpia = SubstationCatalogAdminService.normalizarNombre(o);
            if (claves.add(ClaveNombre.de(limpia))) {
                lista.add(limpia);
            }
        }
        if (lista.size() < 2) {
            throw error("«" + medida + "»: una medida de opciones necesita al menos dos");
        }
        if (String.join(MedidaEntity.SEPARADOR, lista).length() > 500) {
            throw error("«" + medida + "»: las opciones son demasiado largas");
        }
        return lista;
    }

    /**
     * El valor de una visita, normalizado para guardarlo: número con punto y sin ceros de más, {@link #SI} /
     * {@link #NO}, o el texto exacto de la opción. null si viene vacío (no se midió).
     *
     * Un número fuera del rango se guarda igual (QA 2026-12-17: el rango avisa, no bloquea; ver {@link #fueraDeRango}).
     *
     * @throws IllegalArgumentException con el motivo, si no cuadra con el tipo
     */
    public static String normalizar(MedidaEntity m, String valor) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        String v = valor.trim();
        switch (m.getTipo()) {
            case MedidaEntity.NUMERO -> {
                BigDecimal n;
                try {
                    // «0,12» del teclado en español vale igual que «0.12».
                    n = new BigDecimal(v.replace(',', '.'));
                } catch (NumberFormatException e) {
                    throw new IllegalArgumentException("«" + m.getNombre() + "» debe ser un número: «" + v + "»");
                }
                if (Boolean.TRUE.equals(m.getEntero()) && n.stripTrailingZeros().scale() > 0) {
                    throw new IllegalArgumentException("«" + m.getNombre() + "» debe ser un número entero: «" + v + "»");
                }
                return texto(n);
            }
            case MedidaEntity.SI_NO -> {
                String clave = ClaveNombre.de(v);
                if (Set.of("si", "true", "1").contains(clave)) {
                    return SI;
                }
                if (Set.of("no", "false", "0").contains(clave)) {
                    return NO;
                }
                throw new IllegalArgumentException("«" + m.getNombre() + "» es Sí o No: «" + v + "»");
            }
            case MedidaEntity.OPCION -> {
                String clave = ClaveNombre.de(v);
                return m.listaOpciones().stream()
                        .filter(o -> ClaveNombre.de(o).equals(clave))
                        .findFirst()
                        .orElseThrow(() -> new IllegalArgumentException("«" + m.getNombre() + "» no tiene la opción «" + v + "»"));
            }
            default -> throw new IllegalArgumentException("«" + m.getNombre() + "» tiene un tipo desconocido");
        }
    }

    /** El valor guardado de una medida numérica se sale del rango que tiene hoy en Configuración. */
    public static boolean fueraDeRango(MedidaEntity m, String valor) {
        if (m == null || !MedidaEntity.NUMERO.equals(m.getTipo()) || valor == null) {
            return false;
        }
        BigDecimal n;
        try {
            n = new BigDecimal(valor.replace(',', '.'));
        } catch (NumberFormatException e) {
            return false;
        }
        return (m.getMinimo() != null && n.compareTo(m.getMinimo()) < 0)
                || (m.getMaximo() != null && n.compareTo(m.getMaximo()) > 0);
    }

    /** «-0.05 a 0.05 mm», «hasta 500 cm», «desde 1»; null sin rango. */
    public static String rango(MedidaEntity m) {
        if (m == null || (m.getMinimo() == null && m.getMaximo() == null)) {
            return null;
        }
        String u = m.getUnidad() != null ? " " + m.getUnidad() : "";
        if (m.getMinimo() != null && m.getMaximo() != null) {
            return texto(m.getMinimo()) + " a " + texto(m.getMaximo()) + u;
        }
        return m.getMaximo() != null ? "hasta " + texto(m.getMaximo()) + u : "desde " + texto(m.getMinimo()) + u;
    }

    /** «12.5», «-0.12», «3»: sin ceros de más ni notación científica; «sin tope» si es null. */
    static String texto(BigDecimal n) {
        if (n == null) {
            return "sin tope";
        }
        String s = n.stripTrailingZeros().toPlainString();
        return s.length() > LARGO_VALOR ? s.substring(0, LARGO_VALOR) : s;
    }

    private static ResponseStatusException error(String mensaje) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, mensaje);
    }
}
