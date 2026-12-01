package com.agriirrig.crop;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.XpathExpectationsHelper;

import javax.xml.xpath.XPathExpressionException;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.endsWith;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.datasource.url=jdbc:h2:mem:crop-soap")
class CropSoapTest {

    private static final String SOAP_BODY = "/soap:Envelope/soap:Body";
    private static final Map<String, String> NAMESPACES = Map.of(
            "soap", "http://schemas.xmlsoap.org/soap/envelope/",
            "crop", "urn:agriirrig:crops:v1",
            "wsdl", "http://schemas.xmlsoap.org/wsdl/",
            "binding", "http://schemas.xmlsoap.org/wsdl/soap/",
            "xs", "http://www.w3.org/2001/XMLSchema");

    private final TestRestTemplate http;
    private final int port;

    @Autowired
    CropSoapTest(TestRestTemplate http, @LocalServerPort int port) {
        this.http = http;
        this.port = port;
    }

    @Test
    void looksUpCropAndDailyWaterRequirement() throws Exception {
        var crop = send("GetCrop", "<crop:cropCode>  tomato  </crop:cropCode>");
        assertThat(crop.getStatusCode()).isEqualTo(HttpStatus.OK);
        String cropResponse = SOAP_BODY + "/crop:GetCropResponse";
        xpath(cropResponse + "/crop:cropCode").assertString(crop.getBody(), null, "TOMATO");
        xpath(cropResponse + "/crop:name").assertString(crop.getBody(), null, "Tomato");

        var water = send("GetWaterRequirements", "<crop:cropCode>WHEAT</crop:cropCode>");
        assertThat(water.getStatusCode()).isEqualTo(HttpStatus.OK);
        String waterResponse = SOAP_BODY + "/crop:GetWaterRequirementsResponse";
        xpath(waterResponse + "/crop:cropCode").assertString(water.getBody(), null, "WHEAT");
        xpath(waterResponse + "/crop:dailyWaterRequirementMm").assertNumber(water.getBody(), null, 4.0);
    }

    @Test
    void returnsClientFaultsForUnknownAndInvalidCodes() throws Exception {
        var unknown = send("GetWaterRequirements", "<crop:cropCode>UNKNOWN</crop:cropCode>");
        assertClientFault(unknown);
        xpath(SOAP_BODY + "/soap:Fault/faultstring")
                .assertString(unknown.getBody(), null, "Unknown crop code: UNKNOWN");

        assertClientFault(send("GetCrop", "<crop:cropCode>   </crop:cropCode>"));
        assertClientFault(send("GetCrop", ""));
    }

    @Test
    void publishesWsdlAndSchema() throws Exception {
        var wsdl = http.getForEntity("/ws/crops.wsdl", byte[].class);
        assertThat(wsdl.getStatusCode()).isEqualTo(HttpStatus.OK);
        String operations = "/wsdl:definitions/wsdl:portType/wsdl:operation";
        xpath(operations + "[@name='GetCrop']").exists(wsdl.getBody(), null);
        xpath(operations + "[@name='GetWaterRequirements']").exists(wsdl.getBody(), null);
        xpath("/wsdl:definitions/wsdl:service/wsdl:port/binding:address/@location")
                .assertString(wsdl.getBody(), null, "http://localhost:" + port + "/ws");

        var schema = http.getForEntity("/ws/cropSchema.xsd", byte[].class);
        assertThat(schema.getStatusCode()).isEqualTo(HttpStatus.OK);
        xpath("/xs:schema/@targetNamespace").assertString(schema.getBody(), null, NAMESPACES.get("crop"));
        xpath("/xs:schema/xs:element[@name='GetWaterRequirementsResponse']")
                .exists(schema.getBody(), null);
    }

    private ResponseEntity<byte[]> send(String operation, String payload) {
        var headers = new HttpHeaders();
        headers.setContentType(MediaType.TEXT_XML);
        headers.set("SOAPAction", "\"\"");
        String message = """
                <soap:Envelope xmlns:soap="http://schemas.xmlsoap.org/soap/envelope/"
                               xmlns:crop="urn:agriirrig:crops:v1">
                    <soap:Body>
                        <crop:%1$sRequest>%2$s</crop:%1$sRequest>
                    </soap:Body>
                </soap:Envelope>
                """.formatted(operation, payload);
        return http.postForEntity("/ws", new HttpEntity<>(message, headers), byte[].class);
    }

    private static void assertClientFault(ResponseEntity<byte[]> response) throws Exception {
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        xpath(SOAP_BODY + "/soap:Fault/faultcode").assertString(response.getBody(), null, endsWith(":Client"));
    }

    private static XpathExpectationsHelper xpath(String expression) throws XPathExpressionException {
        return new XpathExpectationsHelper(expression, NAMESPACES);
    }
}
