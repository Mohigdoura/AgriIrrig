package com.agriirrig.parcel;

import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class ParcelService {

    private final ParcelRepository repository;

    public ParcelService(ParcelRepository repository) {
        this.repository = repository;
    }

    public List<ParcelResponse> list() {
        return repository.findAll(Sort.by("id")).stream().map(ParcelResponse::from).toList();
    }

    public ParcelResponse get(long id) {
        return ParcelResponse.from(find(id));
    }

    @Transactional
    public ParcelResponse create(ParcelRequest request) {
        Parcel parcel = new Parcel(request.name(), request.areaHectares(), request.cropCode(), request.location());
        return ParcelResponse.from(repository.save(parcel));
    }

    @Transactional
    public ParcelResponse update(long id, ParcelRequest request) {
        Parcel parcel = find(id);
        parcel.update(request.name(), request.areaHectares(), request.cropCode(), request.location());
        return ParcelResponse.from(parcel);
    }

    @Transactional
    public void delete(long id) {
        repository.delete(find(id));
    }

    private Parcel find(long id) {
        return repository.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Parcel " + id + " was not found"));
    }
}
