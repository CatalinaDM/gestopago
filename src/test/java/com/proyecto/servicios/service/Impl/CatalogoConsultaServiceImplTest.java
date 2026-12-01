package com.proyecto.servicios.service.Impl;

import com.proyecto.servicios.entity.gestopago.GestoPagoProducto;
import com.proyecto.servicios.repositorys.gestopago.GestoPagoProductoRepository;
import com.proyecto.servicios.service.CatalogoCacheService;
import com.proyecto.servicios.service.CatalogoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.mock;

@ExtendWith(MockitoExtension.class)
class CatalogoConsultaServiceImplTest {

    @Mock
    private CatalogoCacheService cacheService;

    @Mock
    private GestoPagoProductoRepository productoRepository;

    @Mock
    private CatalogoService catalogoService;

    private CatalogoConsultaServiceImpl consultaService;

    @BeforeEach
    void setUp() {
        consultaService = new CatalogoConsultaServiceImpl(cacheService, productoRepository, catalogoService);
    }

    @Test
    void debeDevolverCatalogoDesdeRedisSinConsultarPostgreSQL() {
        List<GestoPagoProducto> productos = List.of(producto());
        when(cacheService.obtenerCatalogo()).thenReturn(Optional.of(productos));

        List<GestoPagoProducto> resultado = consultaService.obtenerCatalogo();

        assertEquals(productos, resultado);
        verify(productoRepository, never()).findAll();
    }

    @Test
    void debeConsultarPostgreSQLYRepoblarRedisCuandoHayMiss() {
        List<GestoPagoProducto> productos = List.of(producto());
        when(cacheService.obtenerCatalogo()).thenReturn(Optional.empty());
        when(productoRepository.findAll()).thenReturn(productos);

        List<GestoPagoProducto> resultado = consultaService.obtenerCatalogo();

        assertEquals(productos, resultado);
        verify(productoRepository).findAll();
        verify(cacheService).guardarCatalogo(productos);
    }

    @Test
    void debeConsultarGestoPagoCuandoPostgreSQLNoEstaDisponible() {
        List<GestoPagoProducto> productos = List.of(producto());
        when(cacheService.obtenerCatalogo()).thenReturn(Optional.empty());
        when(productoRepository.findAll()).thenThrow(new org.springframework.dao.DataRetrievalFailureException("caida"));
        when(catalogoService.consultarCatalogoExterno()).thenReturn(Optional.of(productos));

        List<GestoPagoProducto> resultado = consultaService.obtenerCatalogo();

        assertEquals(productos, resultado);
        verify(catalogoService).consultarCatalogoExterno();
        verify(cacheService).guardarCatalogo(productos);
    }

    @Test
    void debeAgruparTodasLasTelefoniasEnRecargasYDesbloquearCfe() {
        GestoPagoProducto movistar = crearProducto(1, 124, 1001, "Movistar", 1, "a");
        GestoPagoProducto telcel = crearProducto(2, 133, 1002, "Telcel", 1, "a");
        GestoPagoProducto att = crearProducto(3, 115, 1003, "AT-T", 1, "a");
        GestoPagoProducto unefon = crearProducto(4, 116, 1004, "Unefon", 1, "a");
        GestoPagoProducto virgin = crearProducto(12, 1556, 1005, "Virgin Mobile Paquetes", 1, "a");
        GestoPagoProducto bait = crearProducto(13, 1487, 1006, "Bait", 1, "a");
        GestoPagoProducto afore = crearProducto(1, 778, 1007, "Aportacion AFORE", 2, "b");
        GestoPagoProducto cfe = crearProducto(5, 166, 1008, "CFE", 2, "bc");

        when(cacheService.obtenerCatalogo()).thenReturn(Optional.of(
                List.of(movistar, telcel, att, unefon, virgin, bait, afore, cfe)
        ));

        var categorias = consultaService.obtenerCategorias();
        assertEquals(3, categorias.size());
        assertEquals(1, categorias.get(0).getIdCatTipoServicio());
        assertEquals("Recargas y Telefonía", categorias.get(0).getNombre());
        assertEquals(6, categorias.get(0).getTotalServicios());

        assertEquals(5, categorias.get(1).getIdCatTipoServicio());
        assertEquals("Luz, Gas, TV e Internet", categorias.get(1).getNombre());
        assertEquals(1, categorias.get(1).getTotalServicios());

        assertEquals(8, categorias.get(2).getIdCatTipoServicio());
        assertEquals("Servicios Financieros", categorias.get(2).getNombre());
        assertEquals(1, categorias.get(2).getTotalServicios());

        var serviciosRecargas = consultaService.obtenerServiciosPorCategoria(1);
        assertEquals(6, serviciosRecargas.size());
    }

    private GestoPagoProducto crearProducto(int cat, int idServ, int idProd, String servicio, int tipoFront, String tipoRef) {
        GestoPagoProducto p = new GestoPagoProducto();
        p.setIdCatTipoServicio(cat);
        p.setIdServicio(idServ);
        p.setIdProducto(idProd);
        p.setServicio(servicio);
        p.setProducto(servicio + " $50");
        p.setTipoFront(tipoFront);
        p.setTipoReferencia(tipoRef);
        p.setPrecio("50.00");
        return p;
    }

    private GestoPagoProducto producto() {
        GestoPagoProducto producto = new GestoPagoProducto();
        producto.setIdServicio(56);
        producto.setIdProducto(185);
        producto.setProducto("Recarga");
        return producto;
    }
}
