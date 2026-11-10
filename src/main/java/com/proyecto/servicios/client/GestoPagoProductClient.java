package com.proyecto.servicios.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;

import java.net.URI;

@FeignClient(
    name = "gestoPagoProduct",
    url = "${gestopago.product.url}"
)
public interface GestoPagoProductClient {

    @GetMapping("/sistema/service/getProductList.do")
    String getProductList(
        @RequestHeader("Authorization") String authorization
    );

    @GetMapping
    byte[] getServiceLogo(
        URI uri,
        @RequestHeader("Authorization") String authorization,
        @RequestHeader(value = "X-API-Key", required = false) String apiKey
    );
}