package com.agriirrig.irrigation;

import com.agriirrig.crop.contract.GetWaterRequirementsRequest;
import com.agriirrig.crop.contract.GetWaterRequirementsResponse;
import com.agriirrig.moisture.v1.GetLatestReadingRequest;
import com.agriirrig.moisture.v1.Reading;
import com.agriirrig.moisture.v1.SoilMoistureServiceGrpc;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.oxm.XmlMappingException;
import org.springframework.oxm.jaxb.Jaxb2Marshaller;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.ws.client.WebServiceClientException;
import org.springframework.ws.client.core.WebServiceTemplate;
import org.springframework.ws.soap.SoapVersion;
import org.springframework.ws.soap.client.SoapFaultClientException;
import org.springframework.ws.transport.http.HttpUrlConnectionMessageSender;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

@Component
class RecommendationSources {

    private static final Duration TIMEOUT = Duration.ofSeconds(3);

    private final RestClient parcels;
    private final WebServiceTemplate crops;
    private final ManagedChannel moistureChannel;
    private final SoilMoistureServiceGrpc.SoilMoistureServiceBlockingStub moisture;

    RecommendationSources(RestClient.Builder restClient,
                          @Value("${irrigation.upstreams.parcel-base-url}") String parcelBaseUrl,
                          @Value("${irrigation.upstreams.soil-moisture-target}") String moistureTarget,
                          @Value("${irrigation.upstreams.crop-soap-url}") String cropSoapUrl) {
        var parcelRequests = new SimpleClientHttpRequestFactory();
        parcelRequests.setConnectTimeout(TIMEOUT);
        parcelRequests.setReadTimeout(TIMEOUT);
        parcels = restClient.baseUrl(parcelBaseUrl).requestFactory(parcelRequests).build();

        var marshaller = new Jaxb2Marshaller();
        marshaller.setClassesToBeBound(GetWaterRequirementsRequest.class, GetWaterRequirementsResponse.class);
        var cropRequests = new HttpUrlConnectionMessageSender();
        cropRequests.setConnectionTimeout(TIMEOUT);
        cropRequests.setReadTimeout(TIMEOUT);
        crops = new WebServiceTemplate(marshaller);
        crops.setDefaultUri(cropSoapUrl);
        crops.setMessageSender(cropRequests);

        moistureChannel = ManagedChannelBuilder.forTarget(moistureTarget).usePlaintext().build();
        moisture = SoilMoistureServiceGrpc.newBlockingStub(moistureChannel);
    }

    Parcel getParcel(long parcelId) {
        Parcel parcel;
        try {
            parcel = parcels.get().uri("/api/parcels/{id}", parcelId).retrieve().body(Parcel.class);
        } catch (HttpClientErrorException.NotFound e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Parcel not found", e);
        } catch (RestClientException e) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Parcel service request failed", e);
        }
        if (parcel == null || parcel.id() != parcelId || parcel.areaHectares() == null
                || parcel.areaHectares().signum() <= 0 || parcel.cropCode() == null || parcel.cropCode().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Invalid parcel service response");
        }
        return parcel;
    }

    Reading getLatestReading(long parcelId) {
        Reading reading;
        try {
            reading = moisture.withDeadlineAfter(TIMEOUT.toMillis(), TimeUnit.MILLISECONDS)
                    .getLatestReading(GetLatestReadingRequest.newBuilder().setParcelId(parcelId).build());
        } catch (StatusRuntimeException e) {
            if (e.getStatus().getCode() == Status.Code.NOT_FOUND) {
                throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "No moisture reading for parcel", e);
            }
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Soil moisture service request failed", e);
        }
        double percent = reading.getMoisturePercent();
        if (reading.getId() <= 0 || reading.getParcelId() != parcelId || !reading.hasRecordedAt()
                || !Double.isFinite(percent) || percent < 0 || percent > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Invalid soil moisture service response");
        }
        return reading;
    }

    GetWaterRequirementsResponse getWaterRequirements(String cropCode) {
        var request = new GetWaterRequirementsRequest();
        request.setCropCode(cropCode);
        Object response;
        try {
            response = crops.marshalSendAndReceive(request);
        } catch (SoapFaultClientException e) {
            if (SoapVersion.SOAP_11.getClientOrSenderFaultName().equals(e.getFaultCode())) {
                throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                        "Crop water requirement unavailable for " + cropCode, e);
            }
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Crop service request failed", e);
        } catch (WebServiceClientException | XmlMappingException e) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Crop service request failed", e);
        }
        if (!(response instanceof GetWaterRequirementsResponse requirement)
                || !cropCode.strip().toUpperCase(Locale.ROOT).equals(requirement.getCropCode())
                || requirement.getDailyWaterRequirementMm() == null
                || requirement.getDailyWaterRequirementMm().signum() <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Invalid crop service response");
        }
        return requirement;
    }

    @PreDestroy
    void close() {
        moistureChannel.shutdownNow();
    }

    record Parcel(long id, BigDecimal areaHectares, String cropCode) {
    }
}
