package elearning.common.service;

import java.util.ArrayList;
import java.util.List;

import elearning.common.dto.ApiResponse;
import elearning.common.dto.MetaData;
import elearning.common.mapper.GenericMapper;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Service;

import jakarta.persistence.criteria.Predicate;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
public abstract class GetListPageableService<E, R> { // E: entity, R: response
    private final JpaSpecificationExecutor<E> repository;
    private final GenericMapper<E, R> mapper;

    public GetListPageableService(JpaSpecificationExecutor<E> repository, GenericMapper<E, R> mapper) {
        this.repository = repository;
        this.mapper = mapper;
    }

    protected List<String> getSearchFields() {
        return List.of("name");
    }

    public ApiResponse<List<R>> getList(Pageable pageable) {
        return getList(pageable, null);
    }

    public ApiResponse<List<R>> getList(Pageable pageable, String querySearch) {
        log.info("Executing getList with pageable: {}", pageable);

        // 1. Xây dựng Specification tìm kiếm theo từ khóa
        Specification<E> spec = (root, query, cb) -> {
            if (querySearch == null || querySearch.trim().isEmpty() || getSearchFields() == null) {
                return null;
            }

            List<Predicate> searchPredicates = new ArrayList<>();
            String searchPattern = "%" + querySearch.toLowerCase() + "%";

            for (String field : getSearchFields()) {
                searchPredicates.add(cb.like(cb.lower(root.get(field)), searchPattern));
            }

            return cb.or(searchPredicates.toArray(new Predicate[0]));
        };

        // 2. Query Database
        Page<E> entityPage = repository.findAll(spec, pageable);

        // 3. Tiền xử lý dữ liệu (nếu cần)
        prePaging(entityPage.getContent());

        // 4. Build MetaData
        MetaData metaData = MetaData.builder()
                .currentPage(entityPage.getNumber() + 1)
                .pageSize((long) entityPage.getSize())
                .totalItems(entityPage.getTotalElements())
                .totalPages(entityPage.getTotalPages())
                .build();

        // 5. Map từ Entity sang DTO bằng MapStruct
        List<R> response = entityPage.getContent().stream()
                .map(entity -> mapper.toDto(entity))
                .toList();

        return ApiResponse.<List<R>>builder()
                .code(200)
                .message("Get list successfully")
                .data(response)
                .metaData(metaData)
                .build();
    }

    protected void prePaging(List<E> entities) {
    }
}
