package com.app.usochicamochabackend.order.application.port;

import com.app.usochicamochabackend.common.tabla.ConsultaTabla;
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

     /** Como la anterior, con la búsqueda y el orden de la tabla sobre todas las páginas. */
     Page<OrderWithMachineDTO> buscarOrdenes(Pageable pageable, Boolean ejecutada, ConsultaTabla consulta);

     /** Órdenes de flota por ejecutar y completadas, por módulo. */
     List<ConteoOrdenesResponse> conteos();
}
