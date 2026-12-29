package com.app.usochicamochabackend.order.application.port;

import com.app.usochicamochabackend.order.application.dto.ConteoOrdenesResponse;
import com.app.usochicamochabackend.order.application.dto.OrderWithMachineDTO;
import com.app.usochicamochabackend.order.application.dto.OrdersWithMachinesResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;

public interface GetAllOrdersUseCase {
     Page<OrderWithMachineDTO> getAllOrders(Pageable pageable);

     /** @param ejecutada null = todas, true = completadas, false = por ejecutar */
     Page<OrderWithMachineDTO> getAllOrders(Pageable pageable, Boolean ejecutada);

     /** Órdenes de flota por ejecutar y completadas, por módulo. */
     List<ConteoOrdenesResponse> conteos();
}
