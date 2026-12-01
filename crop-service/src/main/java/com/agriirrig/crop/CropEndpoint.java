package com.agriirrig.crop;

import com.agriirrig.crop.contract.GetCropRequest;
import com.agriirrig.crop.contract.GetCropResponse;
import com.agriirrig.crop.contract.GetWaterRequirementsRequest;
import com.agriirrig.crop.contract.GetWaterRequirementsResponse;
import org.springframework.ws.server.endpoint.annotation.Endpoint;
import org.springframework.ws.server.endpoint.annotation.PayloadRoot;
import org.springframework.ws.server.endpoint.annotation.RequestPayload;
import org.springframework.ws.server.endpoint.annotation.ResponsePayload;
import org.springframework.ws.soap.server.endpoint.annotation.FaultCode;
import org.springframework.ws.soap.server.endpoint.annotation.SoapFault;

import java.util.Locale;

@Endpoint
public class CropEndpoint {

    static final String NAMESPACE = "urn:agriirrig:crops:v1";

    private final CropRepository repository;

    public CropEndpoint(CropRepository repository) {
        this.repository = repository;
    }

    @PayloadRoot(namespace = NAMESPACE, localPart = "GetCropRequest")
    @ResponsePayload
    public GetCropResponse getCrop(@RequestPayload GetCropRequest request) {
        var crop = requireCrop(request.getCropCode());
        var response = new GetCropResponse();
        response.setCropCode(crop.code());
        response.setName(crop.name());
        return response;
    }

    @PayloadRoot(namespace = NAMESPACE, localPart = "GetWaterRequirementsRequest")
    @ResponsePayload
    public GetWaterRequirementsResponse getWaterRequirements(@RequestPayload GetWaterRequirementsRequest request) {
        var crop = requireCrop(request.getCropCode());
        var response = new GetWaterRequirementsResponse();
        response.setCropCode(crop.code());
        response.setDailyWaterRequirementMm(crop.dailyWaterRequirementMm());
        return response;
    }

    private CropRepository.Crop requireCrop(String requestedCode) {
        String code = requestedCode.strip().toUpperCase(Locale.ROOT);
        return repository.findByCode(code).orElseThrow(() -> new UnknownCropException(code));
    }

    @SoapFault(faultCode = FaultCode.CLIENT)
    static class UnknownCropException extends RuntimeException {

        UnknownCropException(String code) {
            super("Unknown crop code: " + code);
        }
    }
}
