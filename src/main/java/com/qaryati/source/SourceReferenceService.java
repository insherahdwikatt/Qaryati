package com.qaryati.source;

import com.qaryati.shared.ResourceNotFoundException;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class SourceReferenceService {
    private final SourceRepository repository;
    public SourceReferenceService(SourceRepository repository) { this.repository = repository; }
    /** Population module port. No route exposes arbitrary anonymous source lookups. */
    public Map<Long, SourceReference> referencesFor(Collection<Long> ids) {
        Map<Long, SourceReference> result = new HashMap<>();
        repository.findAllById(ids).forEach(source -> result.put(source.getId(), SourceReference.from(source)));
        return result;
    }
    @PreAuthorize("hasAnyRole('CONTRIBUTOR', 'VERIFIER', 'ADMINISTRATOR')")
    public void requireSource(Long id) {
        if (!repository.existsById(id)) throw new ResourceNotFoundException();
    }
    public record ReferencePage(List<SourceReference> content, int page, int size, long totalElements, int totalPages,
            boolean first, boolean last, String sort, String direction) {}
    @PreAuthorize("hasAnyRole('CONTRIBUTOR', 'VERIFIER', 'ADMINISTRATOR')")
    public ReferencePage search(SourceSearch request) {
        Specification<Source> filters = (root, query, cb) -> {
            var predicates = new ArrayList<jakarta.persistence.criteria.Predicate>();
            if (request.q() != null && !request.q().isBlank()) {
                String text = request.q().strip().toLowerCase(Locale.ROOT).replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
                predicates.add(cb.like(cb.lower(root.get("title")), "%" + text + "%", '\\'));
            }
            if (request.sourceType() != null) predicates.add(cb.equal(root.get("sourceType"), request.sourceType()));
            return cb.and(predicates.toArray(jakarta.persistence.criteria.Predicate[]::new));
        };
        Sort sort = Sort.by(Sort.Direction.fromString(request.direction()), request.sort());
        if (!request.sort().equals("id")) sort = sort.and(Sort.by("id"));
        var page = repository.findAll(filters, PageRequest.of(request.page(), request.size(), sort));
        return new ReferencePage(page.getContent().stream().map(SourceReference::from).toList(), page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages(), page.isFirst(), page.isLast(), request.sort(), request.direction());
    }
}
