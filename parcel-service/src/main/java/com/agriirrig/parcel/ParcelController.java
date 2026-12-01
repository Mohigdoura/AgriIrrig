package com.agriirrig.parcel;

import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping(ParcelController.PATH)
public class ParcelController {

    static final String PATH = "/api/parcels";

    private final ParcelService service;

    public ParcelController(ParcelService service) {
        this.service = service;
    }

    @GetMapping
    public List<ParcelResponse> list() {
        return service.list();
    }

    @GetMapping("/{id}")
    @ApiResponse(responseCode = "200", description = "Parcel found", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "Parcel not found", content = @Content)
    public ParcelResponse get(@PathVariable long id) {
        return service.get(id);
    }

    @PostMapping
    @ApiResponse(responseCode = "201", description = "Parcel created", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Invalid parcel data", content = @Content)
    public ResponseEntity<ParcelResponse> create(@Valid @RequestBody ParcelRequest request) {
        ParcelResponse parcel = service.create(request);
        return ResponseEntity.created(URI.create(PATH + "/" + parcel.id())).body(parcel);
    }

    @PutMapping("/{id}")
    @ApiResponse(responseCode = "200", description = "Parcel updated", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Invalid parcel data", content = @Content)
    @ApiResponse(responseCode = "404", description = "Parcel not found", content = @Content)
    public ParcelResponse update(@PathVariable long id, @Valid @RequestBody ParcelRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @ApiResponse(responseCode = "204", description = "Parcel deleted")
    @ApiResponse(responseCode = "404", description = "Parcel not found", content = @Content)
    public void delete(@PathVariable long id) {
        service.delete(id);
    }
}
