package com.agriirrig.parcel;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:parcel-api",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
@AutoConfigureMockMvc
class ParcelApiTest {

    private static final String PARCELS = "/api/parcels";
    private static final String PARCEL_JSON = """
            {"name":"North field","areaHectares":2.5,"cropCode":"TOMATO","location":"Nabeul"}
            """;

    private final MockMvc mvc;
    private final ObjectMapper mapper;
    private final ParcelRepository repository;

    @Autowired
    ParcelApiTest(MockMvc mvc, ObjectMapper mapper, ParcelRepository repository) {
        this.mvc = mvc;
        this.mapper = mapper;
        this.repository = repository;
    }

    @BeforeEach
    void clearParcels() {
        repository.deleteAll();
    }

    @Test
    void createsReadsUpdatesAndDeletesParcel() throws Exception {
        var created = mvc.perform(post(PARCELS).contentType(MediaType.APPLICATION_JSON).content(PARCEL_JSON))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("North field"))
                .andExpect(jsonPath("$.areaHectares").value(2.5))
                .andExpect(jsonPath("$.cropCode").value("TOMATO"))
                .andExpect(jsonPath("$.location").value("Nabeul"))
                .andReturn();
        long id = mapper.readTree(created.getResponse().getContentAsString()).get("id").asLong();
        header().string("Location", PARCELS + "/" + id).match(created);

        mvc.perform(get(PARCELS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(id));
        mvc.perform(get(PARCELS + "/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("North field"));

        String updated = """
                {"name":"South field","areaHectares":3.125,"cropCode":"WHEAT","location":"Kef"}
                """;
        mvc.perform(put(PARCELS + "/{id}", id).contentType(MediaType.APPLICATION_JSON).content(updated))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id));
        mvc.perform(get(PARCELS + "/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("South field"))
                .andExpect(jsonPath("$.areaHectares").value(3.125))
                .andExpect(jsonPath("$.cropCode").value("WHEAT"))
                .andExpect(jsonPath("$.location").value("Kef"));

        mvc.perform(delete(PARCELS + "/{id}", id)).andExpect(status().isNoContent());
        mvc.perform(get(PARCELS + "/{id}", id)).andExpect(status().isNotFound());
        mvc.perform(get(PARCELS)).andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void rejectsMissingFieldsAndNonPositiveArea() throws Exception {
        mvc.perform(post(PARCELS).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        String zeroArea = """
                {"name":"North field","areaHectares":0,"cropCode":"TOMATO","location":"Nabeul"}
                """;
        mvc.perform(post(PARCELS).contentType(MediaType.APPLICATION_JSON).content(zeroArea))
                .andExpect(status().isBadRequest());
        mvc.perform(put(PARCELS + "/1").contentType(MediaType.APPLICATION_JSON).content(zeroArea))
                .andExpect(status().isBadRequest());
        mvc.perform(get(PARCELS)).andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void returnsNotFoundForMissingId() throws Exception {
        mvc.perform(get(PARCELS + "/1")).andExpect(status().isNotFound());
        mvc.perform(put(PARCELS + "/1").contentType(MediaType.APPLICATION_JSON).content(PARCEL_JSON))
                .andExpect(status().isNotFound());
        mvc.perform(delete(PARCELS + "/1")).andExpect(status().isNotFound());
    }
}
