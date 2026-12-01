package com.agriirrig.crop;

import org.springframework.boot.web.servlet.ServletRegistrationBean;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.ws.config.annotation.EnableWs;
import org.springframework.ws.config.annotation.WsConfigurerAdapter;
import org.springframework.ws.server.EndpointInterceptor;
import org.springframework.ws.soap.server.endpoint.SoapFaultAnnotationExceptionResolver;
import org.springframework.ws.soap.server.endpoint.interceptor.PayloadValidatingInterceptor;
import org.springframework.ws.transport.http.MessageDispatcherServlet;
import org.springframework.ws.wsdl.wsdl11.DefaultWsdl11Definition;
import org.springframework.xml.xsd.SimpleXsdSchema;
import org.springframework.xml.xsd.XsdSchema;

import java.util.List;

@EnableWs
@Configuration
class CropWebServiceConfiguration extends WsConfigurerAdapter {

    private static final String SOAP_PATH = "/ws";

    @Bean
    ServletRegistrationBean<MessageDispatcherServlet> cropMessageDispatcher(ApplicationContext context) {
        var servlet = new MessageDispatcherServlet();
        servlet.setApplicationContext(context);
        servlet.setTransformWsdlLocations(true);
        return new ServletRegistrationBean<>(servlet, SOAP_PATH + "/*");
    }

    @Bean
    XsdSchema cropSchema() {
        return new SimpleXsdSchema(new ClassPathResource("crops.xsd"));
    }

    @Bean(name = "crops")
    DefaultWsdl11Definition cropWsdl(XsdSchema cropSchema) {
        var wsdl = new DefaultWsdl11Definition();
        wsdl.setPortTypeName("CropPort");
        wsdl.setLocationUri(SOAP_PATH);
        wsdl.setTargetNamespace(CropEndpoint.NAMESPACE);
        wsdl.setSchema(cropSchema);
        return wsdl;
    }

    @Bean
    PayloadValidatingInterceptor cropPayloadValidator() {
        var validator = new PayloadValidatingInterceptor();
        validator.setXsdSchema(cropSchema());
        validator.setValidateRequest(true);
        return validator;
    }

    @Override
    public void addInterceptors(List<EndpointInterceptor> interceptors) {
        interceptors.add(cropPayloadValidator());
    }

    @Bean
    SoapFaultAnnotationExceptionResolver cropFaultResolver() {
        var resolver = new SoapFaultAnnotationExceptionResolver();
        resolver.setOrder(0);
        return resolver;
    }
}
