package com.pearlnails.backend.servicecatalog.service;

import java.util.List;

import org.springframework.transaction.annotation.Transactional;

import com.pearlnails.backend.servicecatalog.category.ServiceCategory;
import com.pearlnails.backend.servicecatalog.category.ServiceCategoryRepository;
import com.pearlnails.backend.servicecatalog.service.dto.CreateServiceRequest;
import com.pearlnails.backend.servicecatalog.service.dto.ServiceResponse;
import com.pearlnails.backend.servicecatalog.service.dto.UpdateServiceRequest;
import com.pearlnails.backend.common.exception.DuplicateResourceException;
import com.pearlnails.backend.common.exception.InvalidOperationException;
import com.pearlnails.backend.common.exception.ResourceNotFoundException;

@org.springframework.stereotype.Service
public class ServiceCatalogService {

    private final ServiceRepository serviceRepository;
    private final ServiceCategoryRepository categoryRepository;

    public ServiceCatalogService(
        ServiceRepository serviceRepository,
        ServiceCategoryRepository categoryRepository
    ) {
        this.serviceRepository = serviceRepository;
        this.categoryRepository = categoryRepository;
    }

    @Transactional(readOnly = true)
    public List<ServiceResponse> getAllServices() {
        return serviceRepository
            .findAllByOrderByCategoryDisplayOrderAscDisplayOrderAscNameAsc()
            .stream()
            .map(ServiceResponse::from)
            .toList();
    }

    @Transactional(readOnly = true)
    public ServiceResponse getServiceById(Long id) {
        return ServiceResponse.from(findServiceById(id));
    }

    @Transactional(readOnly = true)
    public List<ServiceResponse> getServicesByCategory(Long categoryId) {
        return serviceRepository
            .findByCategoryIdOrderByDisplayOrderAscNameAsc(categoryId)
            .stream()
            .map(ServiceResponse::from)
            .toList();
    }

    @Transactional
    public ServiceResponse createService(
        CreateServiceRequest request
    ) {
        ServiceCategory category = findActiveCategory(
            request.categoryId()
        );

        String normalizedName = request.name().trim();

        if (
            serviceRepository.existsByCategoryIdAndNameIgnoreCase(
                category.getId(),
                normalizedName
            )
        ) {
            throw new DuplicateResourceException(
                "A service with that name already exists in this category"
            );
        }

        if (request.bufferMinutes() != null
            && request.bufferMinutes() != 0) {
            throw new InvalidOperationException(
                "Buffer minutes are no longer supported"
            );
        }

        int displayOrder =
            request.displayOrder() != null
                ? request.displayOrder()
                : 0;

        Service service = new Service(
            category,
            normalizedName,
            request.description(),
            request.price(),
            request.durationMinutes(),
            0,
            displayOrder
        );

        Service saved = serviceRepository.save(service);

        return ServiceResponse.from(saved);
    }

    @Transactional
    public ServiceResponse updateService(
        Long id,
        UpdateServiceRequest request
    ) {
        Service service = findServiceById(id);

        ServiceCategory targetCategory = service.getCategory();

        if (request.categoryId() != null) {
            targetCategory = findActiveCategory(
                request.categoryId()
            );
        }

        String targetName = service.getName();

        if (request.name() != null) {
            targetName = request.name().trim();
        }

        if (
            request.categoryId() != null ||
            request.name() != null
        ) {
            serviceRepository
                .findByCategoryIdAndNameIgnoreCase(
                    targetCategory.getId(),
                    targetName
                )
                .filter(existing -> !existing.getId().equals(id))
                .ifPresent(existing -> {
                    throw new DuplicateResourceException(
                        "A service with that name already exists in this category"
                    );
                });
        }

        if (request.categoryId() != null) {
            service.setCategory(targetCategory);
        }

        if (request.name() != null) {
            service.setName(targetName);
        }

        if (request.description() != null) {
            service.setDescription(request.description());
        }

        if (request.price() != null) {
            service.setPrice(request.price());
        }

        if (request.durationMinutes() != null) {
            service.setDurationMinutes(
                request.durationMinutes()
            );
        }

        if (request.bufferMinutes() != null
            && request.bufferMinutes() != 0) {
            throw new InvalidOperationException(
                "Buffer minutes are no longer supported"
            );
        }

        if (request.displayOrder() != null) {
            service.setDisplayOrder(
                request.displayOrder()
            );
        }

        if (request.active() != null) {
            service.setActive(request.active());
        }

        return ServiceResponse.from(service);
    }

    @Transactional
    public void deactivateService(Long id) {
        Service service = findServiceById(id);
        service.setActive(false);
    }

    private Service findServiceById(Long id) {
        return serviceRepository
            .findById(id)
            .orElseThrow(() ->
                new ResourceNotFoundException(
                    "Service not found: " + id
                )
            );
    }

    private ServiceCategory findActiveCategory(Long id) {
        ServiceCategory category = categoryRepository
            .findById(id)
            .orElseThrow(() ->
                new ResourceNotFoundException(
                    "Service category not found: " + id
                )
            );

        if (!category.getActive()) {
            throw new InvalidOperationException(
                "Cannot use an inactive service category"
            );
        }

        return category;
    }
}
