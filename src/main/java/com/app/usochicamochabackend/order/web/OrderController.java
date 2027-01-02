package com.app.usochicamochabackend.order.web;

import com.app.usochicamochabackend.common.tabla.ConsultaTabla;
import com.app.usochicamochabackend.order.application.dto.*;
import com.app.usochicamochabackend.order.application.port.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;


import java.util.List;

@RestController
@RequestMapping("/api/v1/order")
@RequiredArgsConstructor
@Tag(name = "Orders", description = "Endpoints for managing orders")
public class OrderController {

    private final AssignOrderUseCase assignOrderUseCase;
    private final GetAllOrdersUseCase getAllOrdersUseCase;
    private final AssignVehicleOrderUseCase assignVehicleOrderUseCase;
    private final GetAllOrdersByVehicleInspectionIdUseCase getAllOrdersByVehicleInspectionIdUseCase;
    private final GetAllVehicleOrdersUseCase getAllVehicleOrdersUseCase;
    private final GetPendientesOrdenUseCase getPendientesOrdenUseCase;

    @Operation(
            summary = "Assign a new order",
            description = "Creates a new order for a given inspection, assigning it to a specific user with an optional description."
    )
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Order successfully created",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = OrderResponse.class))),
            @ApiResponse(responseCode = "404", description = "Inspection, assigner user, or assigned user not found",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE)),
            @ApiResponse(responseCode = "400", description = "Invalid request data",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE))
    })
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<OrderResponse> assignOrder(
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    description = "Order assignment data including inspectionId, assignerUserId, assignedUserId and description",
                    required = true,
                    content = @Content(schema = @Schema(implementation = AssignOrderRequest.class))
            )
            @RequestBody AssignOrderRequest assignOrderRequest) {

        return ResponseEntity.status(201).body(assignOrderUseCase.assignOrder(assignOrderRequest));
    }

    @Operation(summary = "Lo que está pendiente de orden de trabajo, de todo el sistema",
            description = "ADMIN y SUPERVISOR_OPERATIVO. Una fila por cada área en mal estado o regular de la última "
                    + "inspección de cada máquina, vehículo y moto activos, si no tiene ya una orden, y por cada hallazgo "
                    + "de estación sin atender. Lo malo primero.")
    @GetMapping("/pendientes")
    public ResponseEntity<List<PendienteOrdenResponse>> pendientes() {
        return ResponseEntity.ok(getPendientesOrdenUseCase.pendientes());
    }

    @GetMapping("/all")
    public ResponseEntity<Page<OrderWithMachineDTO>> getAllOrders(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @Parameter(description = "true = completadas, false = por ejecutar; sin él, todas") @RequestParam(required = false) Boolean ejecutada,
            @Parameter(description = "Texto que debe aparecer en las columnas de la lista, en todas las páginas") @RequestParam(required = false) String buscar,
            @Parameter(description = "columna,asc o columna,desc; sin él, lo más reciente primero") @RequestParam(required = false) String orden
    ) {
        Pageable pageable = PageRequest.of(page, size, Sort.by("id").descending());
        ConsultaTabla consulta = new ConsultaTabla(buscar, orden);
        if (!consulta.vacia()) {
            return ResponseEntity.ok(getAllOrdersUseCase.buscarOrdenes(pageable, ejecutada, consulta));
        }
        return ResponseEntity.ok(ejecutada == null ? getAllOrdersUseCase.getAllOrders(pageable)
                : getAllOrdersUseCase.getAllOrders(pageable, ejecutada));
    }

    @Operation(summary = "Cuántas órdenes de flota hay por ejecutar y completadas, por módulo")
    @GetMapping("/conteos")
    public ResponseEntity<List<ConteoOrdenesResponse>> conteos() {
        return ResponseEntity.ok(getAllOrdersUseCase.conteos());
    }

    @Operation(summary = "Create vehicle order", description = "Creates a work order linked to a vehicle pre-operative inspection.")
    @PostMapping(value = "/vehicle", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<OrderWithVehicleDTO> assignVehicleOrder(
            @RequestBody AssignVehicleOrderRequest request) {
        return ResponseEntity.status(201).body(assignVehicleOrderUseCase.assignVehicleOrder(request));
    }

    @Operation(summary = "Get vehicle orders by inspection", description = "Returns all work orders for a given vehicle pre-operative inspection.")
    @GetMapping("/vehicle/{vehicleInspectionId}")
    public ResponseEntity<GetAllOrdersByVehicleInspectionIdResponse> getAllOrdersByVehicleInspectionId(
            @Parameter(description = "PK of `inspeccion_pre_operativa`", required = true, example = "5")
            @PathVariable Long vehicleInspectionId) {
        return ResponseEntity.ok(getAllOrdersByVehicleInspectionIdUseCase.getAllOrdersByVehicleInspectionId(vehicleInspectionId));
    }

    @Operation(summary = "Get all vehicle orders (paginated)",
            description = "Returns all work orders linked to vehicle inspections, sorted by most recent. " +
                    "Con `soloMotos=true` filtra solo motocicletas, con `soloMotos=false` excluye motocicletas; " +
                    "sin el parámetro retorna ambos. El filtro se aplica antes de paginar.")
    @GetMapping("/vehicle/all")
    public ResponseEntity<Page<OrderWithVehicleDTO>> getAllVehicleOrders(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) Boolean soloMotos,
            @Parameter(description = "true = completadas, false = por ejecutar; solo junto con soloMotos") @RequestParam(required = false) Boolean ejecutada,
            @Parameter(description = "Texto que debe aparecer en las columnas de la lista, en todas las páginas; solo junto con soloMotos") @RequestParam(required = false) String buscar,
            @Parameter(description = "columna,asc o columna,desc; sin él, lo más reciente primero; solo junto con soloMotos") @RequestParam(required = false) String orden) {
        Pageable pageable = PageRequest.of(page, size, Sort.by("id").descending());
        ConsultaTabla consulta = new ConsultaTabla(buscar, orden);
        if (soloMotos != null && !consulta.vacia()) {
            return ResponseEntity.ok(getAllVehicleOrdersUseCase.buscarOrdenesVehiculo(pageable, soloMotos, ejecutada, consulta));
        }
        if (soloMotos != null && ejecutada != null) {
            return ResponseEntity.ok(getAllVehicleOrdersUseCase.getAllVehicleOrders(pageable, soloMotos, ejecutada));
        }
        Page<OrderWithVehicleDTO> orders = soloMotos == null
                ? getAllVehicleOrdersUseCase.getAllVehicleOrders(pageable)
                : getAllVehicleOrdersUseCase.getAllVehicleOrders(pageable, soloMotos);
        return ResponseEntity.ok(orders);
    }

}