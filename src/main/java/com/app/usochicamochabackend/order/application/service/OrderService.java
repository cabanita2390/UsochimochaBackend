package com.app.usochicamochabackend.order.application.service;

import com.app.usochicamochabackend.common.tabla.ConsultaTabla;
import com.app.usochicamochabackend.actions.application.port.SaveActionUseCase;
import com.app.usochicamochabackend.auth.application.dto.UserPrincipal;
import com.app.usochicamochabackend.auth.infrastructure.entity.UserEntity;
import com.app.usochicamochabackend.auth.infrastructure.repository.UserRepositoryJpa;
import com.app.usochicamochabackend.exception.ResourceNotFoundException;
import com.app.usochicamochabackend.machine.application.dto.MachineResponse;
import com.app.usochicamochabackend.mapper.MachineMapper;
import com.app.usochicamochabackend.mapper.OrderMapper;
import com.app.usochicamochabackend.notifications.application.NotificationService;
import com.app.usochicamochabackend.order.application.dto.*;
import com.app.usochicamochabackend.order.application.port.*;
import com.app.usochicamochabackend.order.infrastructure.entity.MaintenanceType;
import com.app.usochicamochabackend.order.infrastructure.entity.OrderCounterEntity;
import com.app.usochicamochabackend.vehicle.infrastructure.entity.VehicleEntity;
import com.app.usochicamochabackend.order.infrastructure.entity.OrderEntity;
import com.app.usochicamochabackend.order.infrastructure.repository.OrderCounterRepository;
import com.app.usochicamochabackend.order.infrastructure.repository.OrderRepository;
import com.app.usochicamochabackend.review.infrastructure.entity.InspectionEntity;
import com.app.usochicamochabackend.review.infrastructure.repository.InspectionRepository;
import com.app.usochicamochabackend.vehicleinspection.infrastructure.entity.InspPreOperativaEntity;
import com.app.usochicamochabackend.vehicleinspection.infrastructure.repository.InspPreOperativaRepository;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class OrderService implements AssignOrderUseCase, GetOrderByIdUseCase,
        GetAllOrdersUseCase,
        AssignVehicleOrderUseCase, GetAllOrdersByVehicleInspectionIdUseCase, GetAllVehicleOrdersUseCase {

    private final OrderRepository orderRepository;
    private final OrderCounterRepository orderCounterRepository;
    private final InspectionRepository inspectionRepository;
    private final InspPreOperativaRepository inspPreOperativaRepository;
    private final UserRepositoryJpa userRepository;
    private final SaveActionUseCase saveActionUseCase;
    private final NotificationService notificationService;

    @Transactional
    @Override
    public OrderResponse assignOrder(AssignOrderRequest assignOrderRequest) {
        exigirDatos(assignOrderRequest.inspectionId(), assignOrderRequest.description());
        InspectionEntity inspectionEntity = inspectionRepository.findById(assignOrderRequest.inspectionId())
                .orElseThrow(() -> new ResourceNotFoundException("Inspection not found with ID: " + assignOrderRequest.inspectionId()));

        UserPrincipal userPrincipal = (UserPrincipal) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        Long assignerUserId = userPrincipal.id();

        UserEntity assignerUser = userRepository.findById(assignerUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Assigner user not found with ID: " + assignerUserId));

        String consecutive = generateConsecutive("MQ");
        if (inspectionEntity.getMachine() != null && !Boolean.TRUE.equals(assignOrderRequest.confirmarDuplicada())) {
            exigirSinDuplicada(assignOrderRequest.description(),
                    orderRepository.deLaMaquina(inspectionEntity.getMachine().getId(), false));
        }

        MaintenanceType maintenanceType = assignOrderRequest.maintenanceType() != null
                ? MaintenanceType.valueOf(assignOrderRequest.maintenanceType())
                : null;

        OrderEntity orderEntity = orderRepository.save(
                OrderEntity.builder()
                        .status("Pending")
                        .description(assignOrderRequest.description())
                        .assignerUser(assignerUser)
                        .inspection(inspectionEntity)
                        .orderType(assignOrderRequest.orderType())
                        .maintenanceType(maintenanceType)
                        .maintenanceCategory(assignOrderRequest.maintenanceCategory())
                        .consecutive(consecutive)
                        .build()
        );

        saveActionUseCase.save("El usuario " + assignerUser.getUsername() +
                " ha asignado una orden de trabajo a la inspección realizada a la maquina " + inspectionEntity.getMachine().getName() + " el dia " + orderEntity.getInspection().getDateStamp());
        notificationService.notifyDataUpdate("orders-updated");

        return OrderMapper.toDto(orderEntity);
    }

    @Override
    public OrderResponse getOrderById(Long orderId) {

        return OrderMapper.toDto(orderRepository.findById(orderId).orElseThrow(()->new ResourceNotFoundException("Order not found with ID: " + orderId)));
    }

    @Override
    public Page<OrderWithMachineDTO> getAllOrders(Pageable pageable) {
        return getAllOrders(pageable, null);
    }

    @Override
    public List<ConteoOrdenesResponse> conteos() {
        Pageable una = PageRequest.of(0, 1);
        return List.of(
                new ConteoOrdenesResponse("MAQUINARIA", orderRepository.deMaquinaria(false, una).getTotalElements(),
                        orderRepository.deMaquinaria(true, una).getTotalElements()),
                new ConteoOrdenesResponse("VEHICULO", orderRepository.deVehiculos(false, false, una).getTotalElements(),
                        orderRepository.deVehiculos(false, true, una).getTotalElements()),
                new ConteoOrdenesResponse("MOTO", orderRepository.deVehiculos(true, false, una).getTotalElements(),
                        orderRepository.deVehiculos(true, true, una).getTotalElements()));
    }

    @Override
    public Page<OrderWithMachineDTO> getAllOrders(Pageable pageable, Boolean ejecutada) {
        Page<OrderEntity> orders = ejecutada == null
                ? orderRepository.findAllByInspectionIsNotNull(pageable)
                : orderRepository.deMaquinaria(ejecutada, pageable);
        return respuestaMaquinaria(orders);
    }

    @Override
    public Page<OrderWithMachineDTO> buscarOrdenes(Pageable pageable, Boolean ejecutada, ConsultaTabla consulta) {
        return respuestaMaquinaria(buscar(orderRepository.filasDeMaquinaria(), ejecutada, consulta, pageable));
    }

    /** Busca y ordena con las columnas de la lista y solo carga completas las órdenes de la página. */
    private Page<OrderEntity> buscar(List<FilaOrden> filas, Boolean ejecutada, ConsultaTabla consulta, Pageable pageable) {
        Page<FilaOrden> pagina = FilaOrden.TABLA.pagina(
                filas.stream().filter(f -> ejecutada == null || f.ejecutada() == ejecutada).toList(), consulta, pageable);
        Map<Long, OrderEntity> ordenes = orderRepository.findAllById(pagina.map(FilaOrden::id).getContent()).stream()
                .collect(Collectors.toMap(OrderEntity::getId, Function.identity()));
        return new PageImpl<>(pagina.getContent().stream().map(f -> ordenes.get(f.id())).filter(Objects::nonNull).toList(),
                pageable, pagina.getTotalElements());
    }

    private Page<OrderWithMachineDTO> respuestaMaquinaria(Page<OrderEntity> orders) {
        UserPrincipal userPrincipal = (UserPrincipal) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        saveActionUseCase.save("El usuario " + userPrincipal.username() +
                " ha observado todas la ordenes de trabajo asigandas");

        return orders.map(order -> {
            OrderWithoutInspectionResponse orderDTO = OrderMapper.toDtoWithoutInspection(order);
            MachineResponse machineDTO = null;
            if (order.getInspection() != null && order.getInspection().getMachine() != null) {
                machineDTO = MachineMapper.toResponse(order.getInspection().getMachine());
            }
            return new OrderWithMachineDTO(orderDTO, machineDTO);
        });
    }

    @Transactional
    @Override
    public OrderWithVehicleDTO assignVehicleOrder(AssignVehicleOrderRequest request) {
        exigirDatos(request.vehicleInspectionId(), request.description());
        InspPreOperativaEntity vehicleInspection = inspPreOperativaRepository.findById(request.vehicleInspectionId())
                .orElseThrow(() -> new ResourceNotFoundException("Vehicle inspection not found with ID: " + request.vehicleInspectionId()));

        UserPrincipal userPrincipal = (UserPrincipal) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        UserEntity assignerUser = userRepository.findById(userPrincipal.id())
                .orElseThrow(() -> new ResourceNotFoundException("User not found with ID: " + userPrincipal.id()));

        VehicleEntity vehiculo = vehicleInspection.getVehiculo();
        String tipoNombre = (vehiculo != null && vehiculo.getTipoVehiculo() != null)
                ? vehiculo.getTipoVehiculo().getNombreTipo().toUpperCase(java.util.Locale.ROOT)
                : "";
        String moduleCode = tipoNombre.contains("MOTO") ? "MT" : "VH";
        String consecutive = generateConsecutive(moduleCode);
        if (!Boolean.TRUE.equals(request.confirmarDuplicada())) {
            exigirSinDuplicada(request.description(), orderRepository.delVehiculo(vehicleInspection.getIdVehiculo(), false));
        }

        MaintenanceType maintenanceType = request.maintenanceType() != null
                ? MaintenanceType.valueOf(request.maintenanceType())
                : null;

        OrderEntity order = orderRepository.save(
                OrderEntity.builder()
                        .status("Pending")
                        .description(request.description())
                        .assignerUser(assignerUser)
                        .vehicleInspection(vehicleInspection)
                        .orderType(request.orderType())
                        .maintenanceType(maintenanceType)
                        .maintenanceCategory(request.maintenanceCategory())
                        .consecutive(consecutive)
                        .build()
        );

        String placa = vehiculo != null ? vehiculo.getPlaca() : "";
        saveActionUseCase.save("El usuario " + assignerUser.getUsername() +
                " ha asignado una orden de trabajo a la inspección del vehículo " + placa +
                " del día " + vehicleInspection.getFechaRegistro());
        notificationService.notifyDataUpdate("orders-updated");

        return OrderMapper.toVehicleOrderDTO(order);
    }

    @Transactional
    @Override
    public GetAllOrdersByVehicleInspectionIdResponse getAllOrdersByVehicleInspectionId(Long vehicleInspectionId) {
        InspPreOperativaEntity vehicleInspection = inspPreOperativaRepository.findById(vehicleInspectionId)
                .orElseThrow(() -> new ResourceNotFoundException("Vehicle inspection not found with ID: " + vehicleInspectionId));

        List<OrderEntity> orders = orderRepository.getAllByVehicleInspectionId(vehicleInspectionId);

        UserPrincipal userPrincipal = (UserPrincipal) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        String placa = vehicleInspection.getVehiculo() != null ? vehicleInspection.getVehiculo().getPlaca() : "";
        saveActionUseCase.save("El usuario " + userPrincipal.username() +
                " ha consultado las órdenes de la inspección del vehículo " + placa);

        return new GetAllOrdersByVehicleInspectionIdResponse(
                vehicleInspectionId,
                placa,
                vehicleInspection.getFechaRegistro(),
                OrderMapper.toDtoListWithoutInspection(orders)
        );
    }

    @Transactional
    @Override
    public Page<OrderWithVehicleDTO> getAllVehicleOrders(Pageable pageable) {
        return getAllVehicleOrders(pageable, null);
    }

    @Override
    public Page<OrderWithVehicleDTO> getAllVehicleOrders(Pageable pageable, Boolean soloMotos) {
        Page<OrderEntity> orders;
        if (soloMotos == null) {
            orders = orderRepository.findAllByVehicleInspectionIsNotNull(pageable);
        } else if (soloMotos) {
            orders = orderRepository.findAllByVehicleInspectionIsNotNullAndTipoVehiculo("MOTOCICLETA", pageable);
        } else {
            orders = orderRepository.findAllByVehicleInspectionIsNotNullAndTipoVehiculoNot("MOTOCICLETA", pageable);
        }
        return respuesta(orders);
    }

    @Override
    public Page<OrderWithVehicleDTO> getAllVehicleOrders(Pageable pageable, boolean soloMotos, boolean ejecutada) {
        return respuesta(orderRepository.deVehiculos(soloMotos, ejecutada, pageable));
    }

    @Override
    public Page<OrderWithVehicleDTO> buscarOrdenesVehiculo(Pageable pageable, boolean soloMotos, Boolean ejecutada,
            ConsultaTabla consulta) {
        return respuesta(buscar(orderRepository.filasDeVehiculos(soloMotos), ejecutada, consulta, pageable));
    }

    private Page<OrderWithVehicleDTO> respuesta(Page<OrderEntity> orders) {
        UserPrincipal userPrincipal = (UserPrincipal) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        saveActionUseCase.save("El usuario " + userPrincipal.username() +
                " ha consultado todas las órdenes de vehículos");

        return orders.map(OrderMapper::toVehicleOrderDTO);
    }

    /**
     * Una sola orden abierta por área de cada activo, la misma regla de «Pendientes»: 409 hasta que se confirme que es
     * otro trabajo. Va después del consecutivo, que bloquea su contador: dos personas creándola a la vez pasan de a una.
     */
    private static void exigirSinDuplicada(String descripcion, List<OrderEntity> sinEjecutar) {
        String area = PendientesOrdenService.areaDe(descripcion);
        if (area == null) {
            return;
        }
        String clave = PendientesOrdenService.clave("", area);
        sinEjecutar.stream()
                .filter(o -> PendientesOrdenService.areaDe(o.getDescription()) != null
                        && clave.equals(PendientesOrdenService.clave("", PendientesOrdenService.areaDe(o.getDescription()))))
                .findFirst()
                .ifPresent(o -> {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "«" + area.trim() + "» ya tiene la orden "
                            + (o.getConsecutive() == null ? "N.º " + o.getId() : o.getConsecutive())
                            + " sin ejecutar. Si es otro trabajo, puede crearla de todas formas.");
                });
    }

    private static void exigirDatos(Long inspeccionId, String descripcion) {
        if (inspeccionId == null) {
            throw new IllegalArgumentException("Falta la inspección de la que sale la orden");
        }
        if (descripcion == null || descripcion.isBlank()) {
            throw new IllegalArgumentException("Falta la descripción de la orden");
        }
    }

    @Transactional
    protected String generateConsecutive(String moduleCode) {
        OrderCounterEntity counter = orderCounterRepository.findByModuleCodeForUpdate(moduleCode)
                .orElse(new OrderCounterEntity(moduleCode, 0));
        int newValue = counter.getLastValue() + 1;
        counter.setLastValue(newValue);
        orderCounterRepository.save(counter);
        return "OT-" + moduleCode + "-" + String.format("%05d", newValue);
    }
}
