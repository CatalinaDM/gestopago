package com.proyecto.servicios.service;

import com.proyecto.servicios.entity.gestopago.GestoPagoProducto;
import com.proyecto.servicios.enums.ModoCaptura;
import com.proyecto.servicios.model.catalogo.ProductoFormularioResponse;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Map;

@Component
public class CatalogoClasificadorComponent {

    public static final int CATEGORIA_RECARGAS = 1;
    public static final int CATEGORIA_FINANCIEROS = 8;
    public static final int CATEGORIA_OTROS = 50;
    private static final int ID_SERVICIO_APORTACION_AFORE = 778;

    private static final Map<Integer, String> NOMBRES_CATEGORIAS = Map.ofEntries(
            Map.entry(1, "Recargas y Telefonía"),
            Map.entry(5, "Luz, Gas, TV e Internet"),
            Map.entry(15, "Agua y Organismos"),
            Map.entry(10, "Tarjetas Digitales y Streaming"),
            Map.entry(11, "Videojuegos y Cine"),
            Map.entry(19, "Internet en Casa y Móvil"),
            Map.entry(7, "Gobierno e Impuestos"),
            Map.entry(18, "Transporte y Peajes"),
            Map.entry(9, "Ventas por Catálogo"),
            Map.entry(8, "Servicios Financieros"),
            Map.entry(16, "Entretenimiento y Apuestas"),
            Map.entry(50, "Otros Servicios")
    );

    private static final Map<Integer, Integer> ORDEN_CATEGORIAS = Map.ofEntries(
            Map.entry(1, 1),
            Map.entry(5, 2),
            Map.entry(15, 3),
            Map.entry(10, 4),
            Map.entry(11, 5),
            Map.entry(19, 6),
            Map.entry(7, 7),
            Map.entry(18, 8),
            Map.entry(9, 9),
            Map.entry(8, 10),
            Map.entry(16, 11),
            Map.entry(50, 99)
    );

    public ModoCaptura clasificar(GestoPagoProducto producto) {
        if (producto == null) {
            return ModoCaptura.NO_SOPORTADO;
        }
        return calcularModoCaptura(
                producto.getTipoFront(),
                producto.getIdCatTipoServicio(),
                producto.getTipoReferencia()
        );
    }

    public ModoCaptura clasificar(com.proyecto.servicios.model.gestopago.GestoPagoProducto productoDto) {
        if (productoDto == null) {
            return ModoCaptura.NO_SOPORTADO;
        }
        return calcularModoCaptura(
                productoDto.getTipoFront(),
                productoDto.getIdCatTipoServicio(),
                productoDto.getTipoReferencia()
        );
    }

    public static ModoCaptura calcularModoCaptura(Integer tipoFront, Integer idCatTipoServicio, String tipoReferencia) {
        if (tipoFront == null || tipoFront == 4 || tipoFront == 5 || tipoFront == 30 || tipoFront == 31 || tipoFront == 40) {
            return ModoCaptura.NO_SOPORTADO;
        }

        if (tipoFront == 1) {
            if (idCatTipoServicio != null && (idCatTipoServicio == 10 || idCatTipoServicio == 11)) {
                return ModoCaptura.PREPAGO_PIN;
            }
            return ModoCaptura.RECARGA;
        }

        if (tipoFront == 2) {
            String ref = tipoReferencia != null ? tipoReferencia.trim().toLowerCase() : "";
            if ("b".equals(ref) || "bc".equals(ref) || "a".equals(ref)) {
                return ModoCaptura.PAGO_REFERENCIA;
            }
            if ("c".equals(ref)) {
                return ModoCaptura.PAGO_CODIGO_BARRAS;
            }
            return ModoCaptura.NO_SOPORTADO;
        }

        return ModoCaptura.NO_SOPORTADO;
    }

    public Integer obtenerIdCategoriaAgrupada(GestoPagoProducto producto) {
        if (producto == null || producto.getIdCatTipoServicio() == null) {
            return CATEGORIA_OTROS;
        }
        int rawCat = producto.getIdCatTipoServicio();
        if (rawCat == 1 && Integer.valueOf(ID_SERVICIO_APORTACION_AFORE).equals(producto.getIdServicio())) {
            return CATEGORIA_FINANCIEROS;
        }
        return switch (rawCat) {
            case 1, 2, 3, 4, 12, 13 -> CATEGORIA_RECARGAS;
            case 5, 7, 8, 9, 10, 11, 15, 16, 18, 19 -> rawCat;
            default -> CATEGORIA_OTROS;
        };
    }

    public int obtenerOrdenCategoria(Integer idCategoriaAgrupada) {
        if (idCategoriaAgrupada == null) {
            return 100;
        }
        return ORDEN_CATEGORIAS.getOrDefault(idCategoriaAgrupada, 90);
    }

    public ProductoFormularioResponse toProductoFormularioResponse(GestoPagoProducto producto) {
        ModoCaptura modo = clasificar(producto);

        boolean requiereTelefono = modo == ModoCaptura.RECARGA;
        boolean requiereReferencia = modo == ModoCaptura.PAGO_REFERENCIA || modo == ModoCaptura.PAGO_CODIGO_BARRAS;
        boolean requiereMonto = modo == ModoCaptura.PAGO_REFERENCIA || modo == ModoCaptura.PAGO_CODIGO_BARRAS;
        boolean montoFijo = modo == ModoCaptura.RECARGA || modo == ModoCaptura.PREPAGO_PIN;

        String ref = producto.getTipoReferencia() != null ? producto.getTipoReferencia().trim().toLowerCase() : "";
        String etiquetaCampo = switch (modo) {
            case RECARGA -> ("b".equals(ref) || "bc".equals(ref))
                    ? "Número de cuenta o tag (10 dígitos)"
                    : "Número telefónico (10 dígitos)";
            case PAGO_REFERENCIA -> switch (ref) {
                case "bc" -> "Referencia o código de barras";
                case "a" -> "Número telefónico o referencia";
                default -> "Referencia de pago";
            };
            case PAGO_CODIGO_BARRAS -> "Código de barras";
            case PREPAGO_PIN -> "Entrega de PIN electrónico";
            case NO_SOPORTADO -> "No disponible";
        };

        return ProductoFormularioResponse.builder()
                .idProducto(producto.getIdProducto())
                .nombre(producto.getProducto())
                .precio(parsearPrecio(producto.getPrecio()))
                .modoCaptura(modo)
                .requiereTelefono(requiereTelefono)
                .requiereReferencia(requiereReferencia)
                .requiereMonto(requiereMonto)
                .montoFijo(montoFijo)
                .etiquetaCampo(etiquetaCampo)
                .leyenda(producto.getLegend())
                .build();
    }

    public String obtenerNombreCategoria(Integer idCatTipoServicio) {
        if (idCatTipoServicio == null) {
            return "Otros Servicios";
        }
        return NOMBRES_CATEGORIAS.getOrDefault(idCatTipoServicio, "Categoría " + idCatTipoServicio);
    }

    public BigDecimal parsearPrecio(String precioStr) {
        if (precioStr == null || precioStr.isBlank()) {
            return BigDecimal.ZERO;
        }
        try {
            return new BigDecimal(precioStr.trim());
        } catch (NumberFormatException e) {
            return BigDecimal.ZERO;
        }
    }
}

