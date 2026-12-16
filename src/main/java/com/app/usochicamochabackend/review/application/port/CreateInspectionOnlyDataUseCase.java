package com.app.usochicamochabackend.review.application.port;

import com.app.usochicamochabackend.review.application.dto.InspectionFormRequest;
import com.app.usochicamochabackend.review.application.dto.InspectionFormResponse;

public interface CreateInspectionOnlyDataUseCase {
    InspectionFormResponse createInspectionOnlyData(InspectionFormRequest inspectionFormRequest);

    /** La inspección ya guardada con ese UUID (reintento del móvil que chocó con el índice único). */
    java.util.Optional<InspectionFormResponse> registradaConUuid(String uuid);
}
