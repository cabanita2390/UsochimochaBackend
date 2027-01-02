package com.app.usochicamochabackend.review.application.service;

import com.app.usochicamochabackend.actions.application.port.SaveActionUseCase;
import com.app.usochicamochabackend.auth.application.dto.UserPrincipal;
import com.app.usochicamochabackend.auth.infrastructure.repository.UserRepositoryJpa;
import com.app.usochicamochabackend.exception.BadRequestException;
import com.app.usochicamochabackend.exception.ResourceNotFoundException;
import com.app.usochicamochabackend.machine.infrastructure.entity.MachineEntity;
import com.app.usochicamochabackend.machine.infrastructure.repository.MachineRepository;
import com.app.usochicamochabackend.mapper.ImagesMapper;
import com.app.usochicamochabackend.mapper.InspectionMapper;
import com.app.usochicamochabackend.mapper.MachineMapper;
import com.app.usochicamochabackend.notifications.application.NotificationService;
import com.app.usochicamochabackend.notifications.application.PreventiveAlertCalculationService;
import com.app.usochicamochabackend.notifications.application.RecalculoAlertasPreventivas;
import com.app.usochicamochabackend.shared.event.InspectionCompletedEvent;
import com.app.usochicamochabackend.review.application.dto.*;
import com.app.usochicamochabackend.review.application.port.*;
import com.app.usochicamochabackend.review.infrastructure.entity.ImageEntity;
import com.app.usochicamochabackend.review.infrastructure.entity.InspectionEntity;
import com.app.usochicamochabackend.review.infrastructure.repository.ImageRepository;
import com.app.usochicamochabackend.review.infrastructure.repository.InspectionRepository;
import com.app.usochicamochabackend.review.application.dto.ExpirationNotificationDTO;
import com.app.usochicamochabackend.tire.application.dto.LecturaPresionLlantaResponse;
import com.app.usochicamochabackend.tire.application.port.PresionLlantasInspeccionUseCase;
import com.app.usochicamochabackend.common.tabla.ConsultaTabla;
import com.app.usochicamochabackend.common.tabla.TablaEnMemoria;
import com.app.usochicamochabackend.common.tabla.TablaEnMemoria.Columna;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.context.ApplicationEventPublisher;

@Slf4j
@Service
@RequiredArgsConstructor
public class InspectionService implements CreateInspectionOnlyDataUseCase, SaveInspectionImageUseCase, GetInspectionByIdUseCase, GetInspectionImagesUseCase, GetAllInspectionsWithoutImagesUseCase, GetAllInspectionsForExportUseCase, UpdateInspectionHourMeterUseCase {

    /** Las columnas de la lista en la web ({@code config/table-definitions/dashboard.js}): si allá cambia una, aquí también. */
    private static final TablaEnMemoria<InspectionFormResponse> TABLA = new TablaEnMemoria<>(List.of(
            new Columna<>("fecha", InspectionFormResponse::dateStamp),
            new Columna<>("hora", i -> i.dateStamp() == null ? null : i.dateStamp().toLocalTime()),
            new Columna<>("maquina", i -> i.machine() == null ? null : Stream.of(i.machine().name(), i.machine().model(),
                    i.machine().numInterIdentification()).filter(Objects::nonNull).collect(Collectors.joining(" "))),
            new Columna<>("hourMeter", InspectionFormResponse::hourMeter),
            new Columna<>("leakStatus", InspectionFormResponse::leakStatus),
            new Columna<>("brakeStatus", InspectionFormResponse::brakeStatus),
            new Columna<>("beltsPulleysStatus", InspectionFormResponse::beltsPulleysStatus),
            new Columna<>("tireLanesStatus", InspectionFormResponse::tireLanesStatus),
            new Columna<>("presionLlantas", InspectionFormResponse::presionLlantasEstado),
            new Columna<>("carIgnitionStatus", InspectionFormResponse::carIgnitionStatus),
            new Columna<>("electricalStatus", InspectionFormResponse::electricalStatus),
            new Columna<>("mechanicalStatus", InspectionFormResponse::mechanicalStatus),
            new Columna<>("temperatureStatus", InspectionFormResponse::temperatureStatus),
            new Columna<>("oilStatus", InspectionFormResponse::oilStatus),
            new Columna<>("hydraulicStatus", InspectionFormResponse::hydraulicStatus),
            new Columna<>("coolantStatus", InspectionFormResponse::coolantStatus),
            new Columna<>("structuralStatus", InspectionFormResponse::structuralStatus),
            new Columna<>("expirationDateFireExtinguisher", InspectionFormResponse::expirationDateFireExtinguisher),
            new Columna<>("observations", InspectionFormResponse::observations),
            new Columna<>("greasingAction", InspectionFormResponse::greasingAction),
            new Columna<>("greasingObservations", InspectionFormResponse::greasingObservations),
            new Columna<>("responsable", i -> i.user() == null ? null : i.user().fullName())));

    private final NotificationService notificationService;
    private final InspectionRepository inspectionRepository;
    private final UserRepositoryJpa userRepository;
    private final MachineRepository machineRepository;
    private final ImageRepository imageRepository;
    private final SaveActionUseCase saveActionUseCase;
    private final ApplicationEventPublisher eventPublisher;
    private final PreventiveAlertCalculationService preventiveAlertCalculationService;
    private final RecalculoAlertasPreventivas recalculoAlertas;
    private final com.app.usochicamochabackend.update.application.service.LecturaHorometroMaquina lecturaHorometroMaquina;
    private final PresionLlantasInspeccionUseCase presionLlantasUseCase;
    private final com.fasterxml.jackson.databind.ObjectMapper objectMapper;

    /**
     * Todo o nada (H-25): la inspección, sus presiones y la auditoría quedan juntas. Si la misma inspección
     * llega dos veces a la vez, la segunda choca con el índice único de uuid (V52) y el controlador responde
     * con la que quedó guardada (registradaConUuid, en otra transacción).
     */
    @Override
    @org.springframework.transaction.annotation.Transactional
    public InspectionFormResponse createInspectionOnlyData(InspectionFormRequest request) {
        InspectionEntity entity = InspectionMapper.toEntityWithoutOrdersAndImages(
                request, machineRepository);

        // La inspección queda siempre a nombre de la sesión. La cola del móvil solo envía lo del
        // usuario en sesión (PropietarioColas): el userId del cuerpo sobraba y dejaba registrar a
        // nombre de otro operario.
        UserPrincipal sesion = (UserPrincipal) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        if (request.userId() != null && !request.userId().equals(sesion.id())) {
            log.warn("[Inspección] userId {} distinto de la sesión ({}): se registra a nombre de la sesión",
                    request.userId(), sesion.username());
        }
        entity.setUser(userRepository.findById(sesion.id())
                .orElseThrow(() -> new IllegalArgumentException("User not found")));

        // First, check if an inspection with the same UUID already exists
        Optional<InspectionEntity> existingByUUID = inspectionRepository.findByUUID(entity.getUUID());
        if (existingByUUID.isPresent()) {
            return respuestaDe(existingByUUID.get());
        }

        // Check for identical inspection in the last 12 hours
        LocalDateTime twelveHoursAgo = LocalDateTime.now().minusHours(12);
        List<InspectionEntity> recentInspections = inspectionRepository.findByMachineIdAndUserIdAndDateStampAfter(
                request.machineId(), request.userId(), twelveHoursAgo);

        for (InspectionEntity existing : recentInspections) {
            // Las presiones cuentan: una segunda inspección del día con otras presiones es otra inspección.
            if (isIdenticalInspection(entity, existing)
                    && presionLlantasUseCase.mismasLecturasMaquina(existing.getId(), request.presionesLlantas())) {
                return respuestaDe(existing);
            }
        }

        // Un choque con el índice único de uuid (V52) sale de aquí: lo resuelve el controlador.
        InspectionEntity saved = inspectionRepository.saveAndFlush(entity);
        // Solo reporte: una presión fuera de rango no genera orden ni notificación.
        List<LecturaPresionLlantaResponse> presiones = presionLlantasUseCase.registrarParaInspeccionMaquina(
                saved.getMachine().getId(), saved.getId(), request.presionesLlantas());
        InspectionFormResponse inspectionResponse = InspectionMapper.toDto(
                saved, presionLlantasUseCase.resumen(presiones), presiones);

        notificationService.notifyDataUpdate("inspections-updated");
        if (Boolean.TRUE.equals(saved.getUnexpected())) {
            // JSON (la web lee machine.name y machine.model); antes iba el toString() del record. Se envía
            // después de guardar: si la transacción falla, la web no avisa de una inspección que no existe.
            String json = aJson(inspectionResponse);
            despuesDeGuardar(() -> notificationService.notifyInspection(json));
        }

        MachineEntity machine = saved.getMachine();

        if (isExpiringSoon(machine.getSoat())) {
            ExpirationNotificationDTO soatNotification = new ExpirationNotificationDTO(
                    "SOAT",
                    "⚠️ El SOAT de la máquina '" + machine.getName() + "' vence pronto",
                    MachineMapper.toResponse(machine)
            );
            notificationService.notifySoatRunt(soatNotification.toString());
        }

        if (isExpiringSoon(machine.getRunt())) {
            ExpirationNotificationDTO runtNotification = new ExpirationNotificationDTO(
                    "RUNT",
                    "⚠️ El RUNT de la máquina '" + machine.getName() + "' vence pronto",
                    MachineMapper.toResponse(machine)
            );
            notificationService.notifySoatRunt(runtNotification.toString());
        }

        saveActionUseCase.save("El usuario " + sesion.username() + " hizo una inspeccion a la maquina " + machine.getName());

        // El horómetro de esta inspección es la fuente principal de las alertas de cambio de aceite
        // de maquinaria: se recalculan en segundo plano, sin demorar la respuesta al móvil.
        lecturaHorometroMaquina.refrescar(machine.getId());
        recalculoAlertas.solicitar();

        try {
            Long kmOHoras = saved.getHourMeter() != null ? saved.getHourMeter().longValue() : 0L;

            eventPublisher.publishEvent(new InspectionCompletedEvent(
                this,
                machine.getId(),
                machine.getName(),  // Usar name en lugar de placa
                "MAQUINARIA",       // Tipo por defecto
                kmOHoras,
                saved.getDateStamp()
            ));
        } catch (Exception e) {
            // Log pero no fallar: inspección se guardó, solo falla notificación
            log.warn("Error publicando evento de inspección para máquina: {}", e.getMessage());
        }

        return inspectionResponse;
    }

    @Override
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public Optional<InspectionFormResponse> registradaConUuid(String uuid) {
        return uuid == null ? Optional.empty() : inspectionRepository.findByUUID(uuid).map(this::respuestaDe);
    }

    private static final java.time.format.DateTimeFormatter FECHA = java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private static String horas(Double valor) {
        return java.math.BigDecimal.valueOf(valor).stripTrailingZeros().toPlainString() + " h";
    }

    private String aJson(InspectionFormResponse respuesta) {
        try {
            return objectMapper.writeValueAsString(respuesta);
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            log.warn("No se pudo convertir la inspección {} a JSON para el aviso", respuesta.id(), e);
            return null; // notifyInspection no envía nada con null
        }
    }

    /** Corre la acción cuando la transacción se confirma (o enseguida si no hay transacción). */
    private static void despuesDeGuardar(Runnable accion) {
        if (!org.springframework.transaction.support.TransactionSynchronizationManager.isSynchronizationActive()) {
            accion.run();
            return;
        }
        org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(
                new org.springframework.transaction.support.TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        accion.run();
                    }
                });
    }

    /** La inspección ya registrada, con sus presiones (la respuesta de un reintento es igual a la original). */
    private InspectionFormResponse respuestaDe(InspectionEntity inspeccion) {
        List<LecturaPresionLlantaResponse> presiones = presionLlantasUseCase
                .lecturasPorInspeccionMaquina(List.of(inspeccion.getId())).getOrDefault(inspeccion.getId(), List.of());
        return InspectionMapper.toDto(inspeccion, presionLlantasUseCase.resumen(presiones), presiones);
    }

    private boolean isExpiringSoon(LocalDate date) {
        return date != null && !date.isBefore(LocalDate.now()) &&
                !date.isAfter(LocalDate.now().plusDays(15));
    }

    private boolean isIdenticalInspection(InspectionEntity newInspection, InspectionEntity existing) {
        return newInspection.getMachine().getId().equals(existing.getMachine().getId()) &&
                newInspection.getUser().getId().equals(existing.getUser().getId()) &&
                Objects.equals(newInspection.getUnexpected(), existing.getUnexpected()) &&
                Objects.equals(newInspection.getHourMeter(), existing.getHourMeter()) &&
                Objects.equals(newInspection.getLeakStatus(), existing.getLeakStatus()) &&
                Objects.equals(newInspection.getBrakeStatus(), existing.getBrakeStatus()) &&
                Objects.equals(newInspection.getBeltsPulleysStatus(), existing.getBeltsPulleysStatus()) &&
                Objects.equals(newInspection.getTireLanesStatus(), existing.getTireLanesStatus()) &&
                Objects.equals(newInspection.getCarIgnitionStatus(), existing.getCarIgnitionStatus()) &&
                Objects.equals(newInspection.getElectricalStatus(), existing.getElectricalStatus()) &&
                Objects.equals(newInspection.getMechanicalStatus(), existing.getMechanicalStatus()) &&
                Objects.equals(newInspection.getTemperatureStatus(), existing.getTemperatureStatus()) &&
                Objects.equals(newInspection.getOilStatus(), existing.getOilStatus()) &&
                Objects.equals(newInspection.getHydraulicStatus(), existing.getHydraulicStatus()) &&
                Objects.equals(newInspection.getCoolantStatus(), existing.getCoolantStatus()) &&
                Objects.equals(newInspection.getStructuralStatus(), existing.getStructuralStatus()) &&
                Objects.equals(newInspection.getExpirationDateFireExtinguisher(), existing.getExpirationDateFireExtinguisher()) &&
                Objects.equals(newInspection.getObservations(), existing.getObservations()) &&
                Objects.equals(newInspection.getGreasingAction(), existing.getGreasingAction()) &&
                Objects.equals(newInspection.getGreasingObservations(), existing.getGreasingObservations());
    }

    @Override
    public ImageDTO saveInspectionImage(Long inspectionId, MultipartFile image) throws IOException {
        if (image.getSize() > 1048576L) {
            throw new IllegalArgumentException("Image size exceeds 1000kb limit");
        }

        InspectionEntity inspection = inspectionRepository.findById(inspectionId)
                .orElseThrow(() -> new IllegalArgumentException("Inspection not found"));

        String uuid = inspection.getUUID();

        Path uploadsPath = Paths.get("uploads");
        if (!Files.exists(uploadsPath)) {
            Files.createDirectories(uploadsPath);
        }

        Path inspectionFolder = uploadsPath.resolve(uuid);
        if (!Files.exists(inspectionFolder)) {
            Files.createDirectories(inspectionFolder);
        }

        if (inspection.getImages() != null && !inspection.getImages().isEmpty()) {
            ImageEntity lastImage = inspection.getImages().get(inspection.getImages().size() - 1);
            Path lastImagePath = Paths.get(lastImage.getUrl());

            if (Files.exists(lastImagePath)) {
                if (isDuplicateHalfImage(image, lastImagePath)) {
                    throw new IllegalArgumentException("Duplicate image detected");
                }
            }
        }

        int nextIndex = inspection.getImages() != null ? inspection.getImages().size() + 1 : 1;
        String extension = getFileExtension(image);

        String filename = uuid + "-" + nextIndex + extension;
        Path filePath = inspectionFolder.resolve(filename);

        Files.write(filePath, image.getBytes());

        ImageEntity img = new ImageEntity();
        img.setUrl(filePath.toString());
        img.setInspection(inspection);

        if (inspection.getImages() == null) {
            inspection.setImages(new ArrayList<>());
        }
        inspection.getImages().add(img);

        InspectionEntity inspectionEntity = inspectionRepository.save(inspection);
        List<ImageEntity> images = inspectionEntity.getImages();
        ImageEntity lastImage = images.get(images.size() - 1);
        img.setId(lastImage.getId());

        return ImagesMapper.toDto(img);
    }

    private boolean isDuplicateHalfImage(MultipartFile newImage, Path lastImagePath) throws IOException {
        BufferedImage newImg = ImageIO.read(newImage.getInputStream());
        BufferedImage lastImg = ImageIO.read(lastImagePath.toFile());

        if (newImg == null || lastImg == null) return false;

        int width = Math.min(newImg.getWidth(), lastImg.getWidth());
        int height = Math.min(newImg.getHeight(), lastImg.getHeight());

        BufferedImage newHalf = newImg.getSubimage(0, 0, width, height / 2);
        BufferedImage lastHalf = lastImg.getSubimage(0, 0, width, height / 2);

        for (int y = 0; y < newHalf.getHeight(); y++) {
            for (int x = 0; x < newHalf.getWidth(); x++) {
                if (newHalf.getRGB(x, y) != lastHalf.getRGB(x, y)) {
                    return false;
                }
            }
        }

        return true;
    }

    @Override
    public InspectionDTO getInspectionById(Long inspectionId) {
        InspectionEntity inspection = inspectionRepository.findById(inspectionId)
                .orElseThrow(() -> new IllegalArgumentException("Inspection not found"));

        UserPrincipal userPrincipal = (UserPrincipal) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        saveActionUseCase.save("El usuario " + userPrincipal.username() + " ha observado una inspeccion realizada a la maquina " + inspection.getMachine().getName() + " realizada el dia " + inspection.getDateStamp().toLocalDate());


        List<LecturaPresionLlantaResponse> presiones = presionLlantasUseCase
                .lecturasPorInspeccionMaquina(List.of(inspectionId)).getOrDefault(inspectionId, List.of());
        return InspectionMapper.toDtoWithImagesAndOrders(inspection, presionLlantasUseCase.resumen(presiones), presiones);
    }

    private String getFileExtension(MultipartFile file) {
        String originalFilename = file.getOriginalFilename();
        if (originalFilename != null && originalFilename.contains(".")) {
            return originalFilename.substring(originalFilename.lastIndexOf("."));
        }

        String contentType = file.getContentType();
        if ("image/png".equals(contentType)) {
            return ".png";
        } else if ("image/jpeg".equals(contentType)) {
            return ".jpg";
        }
        return ".bin"; // fallback
    }

    @Override
    public List<ImageDTO> getAllImagesByInspectionId(Long inspectionId) {
        InspectionEntity inspection = inspectionRepository.findById(inspectionId).orElseThrow(() -> new ResourceNotFoundException("Inspection not found"));
        List<ImageEntity> imageEntitiesList = imageRepository.findByInspectionId(inspectionId);

        if (SecurityContextHolder.getContext().getAuthentication().getPrincipal() instanceof UserPrincipal userPrincipal) {
            saveActionUseCase.save("El usuario " + userPrincipal.username() + " ha observado todas las imagenes de la inspeccion realizada a la maquina " + inspection.getMachine().getName() + " realizada el dia " + inspection.getDateStamp().toLocalDate());
        }

        return ImagesMapper.toDtoList(imageEntitiesList);
    }

    @Override
    public Page<InspectionFormResponse> getAllInspectionsWithoutImages(Pageable pageable) {
        Page<InspectionEntity> inspectionsPage = inspectionRepository.findAll(pageable);
        List<InspectionFormResponse> filas = conPresiones(inspectionsPage.getContent());
        registrarConsulta();
        return new PageImpl<>(filas, pageable, inspectionsPage.getTotalElements());
    }

    @Override
    public Page<InspectionFormResponse> buscarInspecciones(Pageable pageable, ConsultaTabla consulta) {
        Page<InspectionFormResponse> pagina = TABLA.pagina(
                conPresiones(inspectionRepository.findTodasRecientesPrimero()), consulta, pageable);
        registrarConsulta();
        return pagina;
    }

    private List<InspectionFormResponse> conPresiones(List<InspectionEntity> inspecciones) {
        Map<Long, List<LecturaPresionLlantaResponse>> presiones = presionLlantasUseCase.lecturasPorInspeccionMaquina(
                inspecciones.stream().map(InspectionEntity::getId).toList());
        return inspecciones.stream().map(e -> {
            List<LecturaPresionLlantaResponse> lecturas = presiones.getOrDefault(e.getId(), List.of());
            return InspectionMapper.toDto(e, presionLlantasUseCase.resumen(lecturas), lecturas);
        }).toList();
    }

    private void registrarConsulta() {
        UserPrincipal userPrincipal = (UserPrincipal) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        saveActionUseCase.save("El usuario " + userPrincipal.username() + " ha observado todas las inspecciones el dia " + LocalDateTime.now());
    }

    @Override
    public List<InspectionEntity> getAllInspectionsForExport() {
        return inspectionRepository.findAllWithMachineAndUser();
    }

    /**
     * Corrige el horómetro en la última inspección que lo trae. Si el valor vigente viene de un cambio de
     * aceite o de un tanqueo más alto, cambiar la inspección no serviría de nada: se dice cuál corregir.
     */
    @Override
    @org.springframework.transaction.annotation.Transactional
    public void updateHourMeter(Long machineId, Double newHourMeter) {
        if (newHourMeter == null || newHourMeter <= 0) {
            throw new BadRequestException("El horómetro debe ser un valor mayor a 0.");
        }
        var otra = lecturaHorometroMaquina.ultimaSinInspeccion(machineId);
        if (otra != null && otra.horometro() > newHourMeter) {
            throw new BadRequestException("No se puede dejar en " + horas(newHourMeter) + ": " + otra.origen().texto()
                    + (otra.fecha() != null ? " (" + FECHA.format(otra.fecha()) + ")" : "") + " registró "
                    + horas(otra.horometro()) + ". Si ese valor es el errado, corríjalo en ese registro.");
        }
        InspectionEntity last = inspectionRepository.getLastInspectionConHorometro(machineId);
        if (last == null) last = inspectionRepository.getLastInspection(machineId);
        if (last == null) {
            throw new ResourceNotFoundException("La máquina no tiene inspecciones para corregir el horómetro.");
        }
        last.setHourMeter(newHourMeter);
        inspectionRepository.saveAndFlush(last);
        lecturaHorometroMaquina.refrescar(machineId);

        UserPrincipal userPrincipal = (UserPrincipal) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        saveActionUseCase.save("El usuario " + userPrincipal.username() + " corrigió el horómetro de la máquina " + last.getMachine().getName() + " a " + newHourMeter);

        preventiveAlertCalculationService.calculateAndEmitAlerts();
    }
}