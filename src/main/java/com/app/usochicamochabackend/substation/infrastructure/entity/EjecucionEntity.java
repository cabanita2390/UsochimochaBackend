package com.app.usochicamochabackend.substation.infrastructure.entity;

import com.app.usochicamochabackend.auth.infrastructure.entity.UserEntity;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Data
@Entity
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "mant_ejecucion")
public class EjecucionEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private LocalDate fecha;

    @Column(name = "mes_ejecucion", nullable = false)
    private Integer mesEjecucion;

    @Column(name = "semana_ejecucion", nullable = false)
    private Integer semanaEjecucion;

    @ManyToOne
    @JoinColumn(name = "usuario_id", nullable = false)
    private UserEntity usuario;

    @ManyToOne
    @JoinColumn(name = "estacion_id", nullable = false)
    private EstacionEntity estacion;

    @ManyToOne
    @JoinColumn(name = "disciplina_id", nullable = false)
    private DisciplinaEntity disciplina;

    @Column(name = "tipo_mantenimiento", nullable = false)
    private String tipoMantenimiento; // PREVENTIVO / CORRECTIVO / PREDICTIVO / NO_PROGRAMADO

    @Column(name = "tipo_actividad", nullable = false)
    private String tipoActividad; // INSPECCION / MANTENIMIENTO / NO_PROGRAMADO / OTRO

    @ManyToOne
    @JoinColumn(name = "actividad_id")
    private ActividadEntity actividad; // NULL si no vino de una cita del cronograma

    @ManyToOne
    @JoinColumn(name = "programacion_id")
    private ProgramacionEntity programacion; // NULL si no vino de una cita del cronograma

    @Column(name = "es_programada", nullable = false)
    private Boolean esProgramada; // derivado de la ruta tomada por el técnico, no un dropdown

    @Column(name = "motivo_no_catalogado")
    private String motivoNoCatalogado; // NO_PROGRAMADO / OTRO — NULL cuando actividad IS NOT NULL

    @Column(nullable = false)
    private String resultado; // CONFORME / CON_HALLAZGOS / REQUIERE_INTERVENCION

    @Column(nullable = false, columnDefinition = "TEXT")
    private String observaciones;

    @Column(name = "descripcion_libre", columnDefinition = "TEXT")
    private String descripcionLibre; // requerido cuando actividad IS NULL

    @Column(name = "uuid_cliente", nullable = false, unique = true)
    private UUID uuidCliente; // idempotencia offline (móvil)

    // La orden de trabajo que esta visita ejecutó; null en citas e imprevistos. Fuera de
    // equals/hashCode/toString: la orden apunta de vuelta a esta ejecución.
    @ManyToOne
    @JoinColumn(name = "orden_id")
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private OrdenTrabajoEntity orden;

    @ManyToMany
    @JoinTable(name = "mant_ejecucion_conjunto",
            joinColumns = @JoinColumn(name = "ejecucion_id"),
            inverseJoinColumns = @JoinColumn(name = "conjunto_id"))
    @Builder.Default
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Set<ConjuntoEntity> conjuntos = new HashSet<>();

    /**
     * Elementos marcados, cada uno con su conjunto (V54). Se cambia siempre sobre esta misma lista
     * (clear + add), nunca reemplazándola: orphanRemoval borra las filas quitadas.
     */
    @OneToMany(mappedBy = "ejecucion", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    @Builder.Default
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private List<EjecucionElementoEntity> elementos = new ArrayList<>();

    /** Repuestos cambiados (V55). Mismo manejo que {@link #elementos}: se cambia la lista, no se reemplaza. */
    @OneToMany(mappedBy = "ejecucion", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    @Builder.Default
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private List<EjecucionRepuestoEntity> repuestos = new ArrayList<>();

    /** Horas de funcionamiento leídas (V55). */
    @OneToMany(mappedBy = "ejecucion", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    @Builder.Default
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private List<LecturaHorasEntity> lecturasHoras = new ArrayList<>();

    @Column(name = "conjunto_otro", length = 200)
    private String conjuntoOtro; // texto de "Otros"; null si no se usó

    @Column(name = "elemento_otro", length = 200)
    private String elementoOtro;

    /** Por qué no se hizo a tiempo (V60): un motivo de la lista; null si fue «Otro» o la cita no estaba vencida. */
    @ManyToOne
    @JoinColumn(name = "motivo_retraso_id")
    private MotivoRetrasoEntity motivoRetraso;

    /** Texto de «Otro motivo» (solo cuando motivoRetraso es null). */
    @Column(name = "motivo_retraso_detalle", length = 300)
    private String motivoRetrasoDetalle;

    /** «¿Otro componente crítico? Escribe cuál» (V61, P2); null si no escribió. */
    @Column(name = "critico_otro", length = 200)
    private String criticoOtro;

    /** El administrador ya revisó {@link #criticoOtro} en «Por revisar». */
    @Builder.Default
    @Column(name = "critico_otro_visto", nullable = false)
    private Boolean criticoOtroVisto = false;

    /**
     * Sube con cada edición (V66, auditoría S-03). Quien edita manda la que leyó: si otra persona guardó
     * mientras tanto, se responde 409 en vez de pisar sus cambios. No es {@code @Version} de JPA a propósito:
     * solo cuentan las ediciones, no cada cambio de estado que hace el sistema.
     */
    @Builder.Default
    @org.hibernate.annotations.ColumnDefault("0")
    @Column(nullable = false)
    private Integer version = 0;

    /** Una edición más (ver {@link #version}). */
    public void subirVersion() {
        version = (version == null ? 0 : version) + 1;
    }
}
