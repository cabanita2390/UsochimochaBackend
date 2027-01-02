package com.app.usochicamochabackend.review.application.port;

import com.app.usochicamochabackend.common.tabla.ConsultaTabla;
import com.app.usochicamochabackend.review.application.dto.InspectionFormResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;

public interface GetAllInspectionsWithoutImagesUseCase {
    Page<InspectionFormResponse> getAllInspectionsWithoutImages(Pageable pageable);

    /** Como la anterior, con la búsqueda y el orden de la tabla sobre todas las páginas. */
    Page<InspectionFormResponse> buscarInspecciones(Pageable pageable, ConsultaTabla consulta);
}
