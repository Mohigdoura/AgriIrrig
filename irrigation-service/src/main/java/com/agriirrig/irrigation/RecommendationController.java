package com.agriirrig.irrigation;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping(RecommendationController.PATH)
class RecommendationController {

    static final String PATH = "/api/recommendations";

    private final RecommendationService service;
    private final RecommendationRepository repository;

    RecommendationController(RecommendationService service, RecommendationRepository repository) {
        this.service = service;
        this.repository = repository;
    }

    @PostMapping
    ResponseEntity<Recommendation> create(@Valid @RequestBody CreateRecommendationRequest request) {
        Recommendation saved = service.create(request.parcelId());
        return ResponseEntity.created(URI.create(PATH + "/" + saved.id())).body(saved);
    }

    @GetMapping("/{id}")
    Recommendation get(@PathVariable @Positive long id) {
        return repository.findById(id).orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Recommendation not found"));
    }

    @GetMapping
    List<Recommendation> history(@RequestParam @Positive long parcelId) {
        return repository.findByParcelId(parcelId);
    }

    record CreateRecommendationRequest(@Positive long parcelId) {
    }
}
