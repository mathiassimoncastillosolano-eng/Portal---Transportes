package com.transportes.dashboard;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.server.ResponseStatusException;

import com.transportes.RelojPruebaConfiguracion;
import com.transportes.RelojPruebaConfiguracion.RelojPrueba;
import com.transportes.dashboard.dto.DatosComercialDto;
import com.transportes.dashboard.dto.IncidenciaDto;
import com.transportes.dashboard.dto.OcupacionDiaDto;
import com.transportes.dashboard.dto.PasajeComercialDto;
import com.transportes.dashboard.dto.SalidaRiesgoDto;
import com.transportes.dashboard.servicios.DashboardComercialServicio;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Dashboard comercial (pantallas de Gerencia) contra H2. "Hoy" = 12/10/2026 10:00 en Lima.
 *
 *   Ruta 1: Lima → Cusco      · bus 1 (4 asientos)  · viaje 4 salió el 01/10, viaje 5 sale el 13/10, viaje 9 el 20/10
 *   Ruta 2: Cusco → Arequipa  · bus 2 (10 asientos) · viaje 8 salió el 10/10 sin ventas, viaje 6 sale el 14/10
 *
 * Ventas PRODUCTION válidas: 3 pasajes web (dos del viaje 4 y uno del viaje 5) y 1 pasaje vendido en el mostrador
 * de Lima (viaje 6), cobrado en efectivo por un empleado. No cuentan: una de prueba (SANDBOX), una sin pagar y una
 * reembolsada.
 */
@ActiveProfiles("test")
@Import(RelojPruebaConfiguracion.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "spring.datasource.url=jdbc:h2:mem:dashboardcomercial;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
    "spring.sql.init.schema-locations=classpath:schema-test.sql,classpath:schema-reserva-test.sql,classpath:schema-dashboard-test.sql"
})
class DashboardComercialIntegracionTest {

    static final String CLAVE = "ClaveComercial2026!";

    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired RelojPrueba reloj;
    @Autowired DashboardComercialServicio servicio;
    @Autowired PasswordEncoder encoder;
    @Autowired ObjectMapper json;
    final HttpClient http = HttpClient.newHttpClient();

    int idUsuario;

    @BeforeEach
    void preparar() {
        reloj.fijar(LocalDateTime.of(2026, 10, 12, 10, 0));
        for (String tabla : List.of("auditoria_pago", "postergacion", "pasaje", "pago", "operacion_pago", "venta", "viaje_asiento",
                "pasajero", "metodo_pago", "viaje", "bus", "programacion_viaje", "ruta", "agencia", "tipo_bus", "ubicacion",
                "empleado", "usuario")) {
            jdbc.update("DELETE FROM " + tabla);
        }
        jdbc.update("INSERT INTO ubicacion(id_ubicacion,nombre,activa) OVERRIDING SYSTEM VALUE "
                + "VALUES(1,'Lima',true),(2,'Cusco',true),(3,'Arequipa',true),(4,'Tumbes',true),(5,'Ica',false)");
        jdbc.update("INSERT INTO agencia(id_agencia,id_ubicacion,nombre_agencia,activa) VALUES"
                + "(1,1,'Ruta Libre - Lima',true),(2,2,'Ruta Libre - Cusco',true),(3,3,'Ruta Libre - Arequipa',true),"
                + "(4,4,'Ruta Libre - Tumbes',true),(5,5,'Ruta Libre - Ica',true),(6,1,'Ruta Libre - Lima 2',true)");
        jdbc.update("INSERT INTO ruta(id_ruta,id_agencia_origen,id_agencia_destino,activa) VALUES(1,1,2,true),(2,2,3,true)");
        jdbc.update("INSERT INTO programacion_viaje(id_programacion,id_ruta,activa) VALUES(1,1,true),(2,2,true)");
        jdbc.update("INSERT INTO tipo_bus(id_tipo_bus,nombre_tipo) OVERRIDING SYSTEM VALUE VALUES(1,'Bus Cama')");
        jdbc.update("INSERT INTO bus(id_bus,id_tipo_bus,activo,capacidad_asientos) VALUES(1,1,true,4),(2,1,true,10)");
        insertarViaje(4, 1, 1, "2026-10-01");
        insertarViaje(5, 1, 1, "2026-10-13");
        insertarViaje(9, 1, 1, "2026-10-20");
        insertarViaje(8, 2, 2, "2026-10-10");
        insertarViaje(6, 2, 2, "2026-10-14");
        for (int asiento = 1; asiento <= 4; asiento++) {
            insertarAsiento(asiento, 4);
        }
        insertarAsiento(5, 5);
        insertarAsiento(6, 5);
        insertarAsiento(7, 6);
        jdbc.update("INSERT INTO pasajero(tipo_documento,numero_documento,nombres,apellidos) VALUES('DNI','11111111','ANA','LOPEZ')");
        jdbc.update("INSERT INTO metodo_pago(nombre_metodo) VALUES('Culqi - Yape'),('Efectivo')");
        idUsuario = crearUsuario("cliente");

        int conCambio = insertarVenta("2026-10-10T08:00", "PRODUCTION", "PAGADA", "APROBADO", 1, "40.00");
        insertarVenta("2026-10-11T12:00", "PRODUCTION", "PAGADA", "APROBADO", 2, "50.00");
        insertarVenta("2026-10-12T09:00", "PRODUCTION", "PAGADA", "APROBADO", 5, "60.00");
        insertarVenta("2026-10-11T10:00", "SANDBOX", "PAGADA", "APROBADO", 3, "99.00");
        insertarVenta("2026-10-11T11:00", "PRODUCTION", "PENDIENTE", "PENDIENTE", 6, "70.00");
        int reembolsada = insertarVenta("2026-10-11T13:00", "PRODUCTION", "PAGADA", "APROBADO", 4, "80.00");
        insertarOperacion("REF-1", "REEMBOLSADO", reembolsada, "2026-10-11T13:00");
        insertarOperacion("REF-2", "RECHAZADO", null, "2026-10-09T15:00");

        // Un cambio de fecha hecho por un empleado (agencia), con 15 soles de diferencia.
        int empleado = crearEmpleado("AGENCIA");
        // Una venta en mostrador: un intento rechazado y luego el cobro en efectivo aprobado (sin fila en pago).
        insertarVentaAgencia("2026-10-11T15:00", 7, "45.00", empleado);
        int pasaje = jdbc.queryForObject("SELECT id_pasaje FROM pasaje WHERE id_venta = ?", Integer.class, conCambio);
        jdbc.update("INSERT INTO postergacion(id_pasaje,id_venta,id_viaje_anterior,id_viaje_nuevo,"
                + "id_viaje_asiento_anterior,id_viaje_asiento_nuevo,importe_adicional,fecha_postergacion,id_empleado) "
                + "VALUES(?,?,4,4,1,1,15,?,?)", pasaje, conCambio, LocalDateTime.of(2026, 10, 11, 9, 0), empleado);
    }

    @Test
    void traeLosPasajesValidosConCanalServicioYMetodoDePago() {
        DatosComercialDto datos = servicio.obtener(null);

        assertEquals("PRODUCTION", datos.entorno());
        assertEquals(LocalDate.of(2026, 10, 12), datos.hoy());
        assertEquals(LocalDate.of(2026, 4, 16), datos.desde());
        assertEquals(4, datos.pasajes().size());

        PasajeComercialDto primero = datos.pasajes().get(0);
        assertEquals("WEB", primero.canal());
        assertEquals(LocalDateTime.of(2026, 10, 10, 8, 0), primero.fechaVenta());
        assertEquals(0, new BigDecimal("40.00").compareTo(primero.precio()));
        assertEquals("Lima", primero.origen());
        assertEquals("Cusco", primero.destino());
        assertEquals("Bus Cama", primero.servicio());
        assertEquals("Yape", primero.metodoPago());
        assertEquals(LocalDateTime.of(2026, 10, 1, 8, 0), primero.salida());
        assertEquals(4L, primero.idViaje());
        assertEquals(null, primero.idEmpleado());
        assertEquals(null, primero.vendedor());

        assertEquals(1, servicio.obtener("sandbox").pasajes().size());
    }

    @Test
    void listaTodasLasCiudadesConAgenciaAunqueNoTenganVentas() {
        // Tumbes no tiene ventas pero sí aparece; Ica no, porque la ciudad está inactiva; Lima (2 agencias) sale una vez.
        assertEquals(List.of("Arequipa", "Cusco", "Lima", "Tumbes"), servicio.obtener(null).ciudades());
    }

    @Test
    void reconoceLaVentaEnMostradorPorSuCobroAprobado() {
        List<PasajeComercialDto> agencia = servicio.obtener(null).pasajes().stream()
                .filter(pasaje -> pasaje.canal().equals("AGENCIA")).toList();

        assertEquals(1, agencia.size());
        PasajeComercialDto pasaje = agencia.get(0);
        assertEquals(0, new BigDecimal("45.00").compareTo(pasaje.precio()));
        assertEquals("Efectivo", pasaje.metodoPago());
        assertEquals("Prueba Comercial", pasaje.vendedor());
        assertEquals("Lima", pasaje.sede());
        assertEquals("Cusco", pasaje.origen());
    }

    @Test
    void separaLasIncidenciasPorTipoYCanal() {
        List<IncidenciaDto> incidencias = servicio.obtener(null).incidencias();

        assertEquals(List.of(
                new IncidenciaDto(IncidenciaDto.PAGO_FALLIDO, "WEB", LocalDate.of(2026, 10, 9), new BigDecimal("50.00")),
                new IncidenciaDto(IncidenciaDto.POSTERGACION, "AGENCIA", LocalDate.of(2026, 10, 11), new BigDecimal("15.00")),
                new IncidenciaDto(IncidenciaDto.REEMBOLSO, "WEB", LocalDate.of(2026, 10, 11), new BigDecimal("50.00")),
                new IncidenciaDto(IncidenciaDto.PAGO_FALLIDO, "AGENCIA", LocalDate.of(2026, 10, 11), new BigDecimal("45.00"))),
                incidencias);
    }

    @Test
    void laOcupacionUsaLaCapacidadDelBusYSoloSalidasQueYaPartieron() {
        DatosComercialDto datos = servicio.obtener(null);

        // 01/10: viaje 4 con 2 de 4 asientos vendidos. 10/10: viaje 8 sin ventas (10 asientos).
        assertEquals(List.of(
                new OcupacionDiaDto(LocalDate.of(2026, 10, 1), null, null, 4, 2),
                new OcupacionDiaDto(LocalDate.of(2026, 10, 10), null, null, 10, 0)), datos.ocupacionRed());
        // Solo aparece la ruta que tuvo ventas.
        assertEquals(List.of(new OcupacionDiaDto(LocalDate.of(2026, 10, 1), "Lima", "Cusco", 4, 2)),
                datos.ocupacionRutas());
    }

    @Test
    void avisaLasProximasSalidasConBajaVenta() {
        DatosComercialDto datos = servicio.obtener(null);

        // Viaje 5: 1 de 4 (25 %). Viaje 6: 1 de 10 (vendido en mostrador). El viaje 9 sale después de las 72 horas.
        assertEquals(2, datos.totalSalidasEnRiesgo());
        assertEquals(List.of(
                new SalidaRiesgoDto("Lima", "Cusco", LocalDateTime.of(2026, 10, 13, 8, 0), 4, 1),
                new SalidaRiesgoDto("Cusco", "Arequipa", LocalDateTime.of(2026, 10, 14, 8, 0), 10, 1)),
                datos.salidasEnRiesgo());
    }

    @Test
    void rechazaUnEntornoNoValido() {
        ResponseStatusException error = assertThrows(ResponseStatusException.class, () -> servicio.obtener("OTRO"));
        assertEquals(400, error.getStatusCode().value());
    }

    @Test
    void soloElGerentePuedeVerlo() throws Exception {
        assertEquals(401, pedir("/api/dashboard/comercial", null).statusCode());
        assertEquals(403, pedir("/api/dashboard/comercial", tokenDe("AGENCIA")).statusCode());

        HttpResponse<String> respuesta = pedir("/api/dashboard/comercial", tokenDe("GERENTE"));
        assertEquals(200, respuesta.statusCode(), respuesta.body());
        JsonNode cuerpo = json.readTree(respuesta.body());
        assertEquals("2026-10-12", cuerpo.get("hoy").asText());
        assertEquals("2026-10-10T08:00:00", cuerpo.get("pasajes").get(0).get("fechaVenta").asText());
    }

    // ---------- Ayudantes ----------

    void insertarViaje(int id, int programacion, int bus, String fecha) {
        jdbc.update("INSERT INTO viaje(id_viaje,id_programacion,id_bus,fecha_salida,hora_salida,estado_viaje) "
                + "VALUES(?,?,?,DATE '" + fecha + "',CAST('08:00:00' AS TIME),'PROGRAMADO')", id, programacion, bus);
    }

    void insertarAsiento(int id, int viaje) {
        jdbc.update("INSERT INTO viaje_asiento(id_viaje_asiento,id_viaje,precio,estado_viaje_asiento) "
                + "VALUES(?,?,50,'OCUPADO')", id, viaje);
    }

    /** Crea una venta con su pago y un pasaje en el asiento indicado; devuelve el id de la venta. */
    int insertarVenta(String fechaHora, String entorno, String estadoVenta, String estadoPago, int idViajeAsiento,
            String precio) {
        jdbc.update("INSERT INTO venta(fecha_venta,monto_total,estado_venta,entorno) VALUES(?,?,?,?)",
                LocalDateTime.parse(fechaHora), new BigDecimal(precio), estadoVenta, entorno);
        int venta = jdbc.queryForObject("SELECT MAX(id_venta) FROM venta", Integer.class);
        int metodo = jdbc.queryForObject("SELECT MIN(id_metodo_pago) FROM metodo_pago", Integer.class);
        int pasajero = jdbc.queryForObject("SELECT MIN(id_pasajero) FROM pasajero", Integer.class);
        jdbc.update("INSERT INTO pago(id_venta,id_metodo_pago,monto,estado_pago) VALUES(?,?,?,?)",
                venta, metodo, new BigDecimal(precio), estadoPago);
        jdbc.update("INSERT INTO pasaje(id_venta,id_pasajero,id_viaje_asiento,precio) VALUES(?,?,?,?)",
                venta, pasajero, idViajeAsiento, new BigDecimal(precio));
        return venta;
    }

    /** Venta en mostrador: venta y pasaje, un cobro rechazado y otro aprobado en auditoria_pago (no usa la tabla pago). */
    void insertarVentaAgencia(String fechaHora, int idViajeAsiento, String precio, int empleado) {
        jdbc.update("INSERT INTO venta(fecha_venta,monto_total,estado_venta,entorno) VALUES(?,?,'PAGADA','PRODUCTION')",
                LocalDateTime.parse(fechaHora), new BigDecimal(precio));
        int venta = jdbc.queryForObject("SELECT MAX(id_venta) FROM venta", Integer.class);
        int pasajero = jdbc.queryForObject("SELECT MIN(id_pasajero) FROM pasajero", Integer.class);
        int efectivo = jdbc.queryForObject("SELECT id_metodo_pago FROM metodo_pago WHERE nombre_metodo = 'Efectivo'",
                Integer.class);
        jdbc.update("INSERT INTO pasaje(id_venta,id_pasajero,id_viaje_asiento,precio) VALUES(?,?,?,?)",
                venta, pasajero, idViajeAsiento, new BigDecimal(precio));
        for (String resultado : List.of("RECHAZADO", "APROBADO")) {
            jdbc.update("INSERT INTO auditoria_pago(id_venta,concepto,id_metodo_pago,monto,resultado,clave_idempotencia,"
                    + "id_empleado,fecha_intento) VALUES(?,'VENTA',?,?,?,?,?,?)", venta, efectivo, new BigDecimal(precio),
                    resultado, "AG-" + resultado, empleado, LocalDateTime.parse(fechaHora));
        }
    }

    void insertarOperacion(String referencia, String estado, Integer idVenta, String fechaHora) {
        jdbc.update("INSERT INTO operacion_pago(referencia_externa,clave_idempotencia,id_viaje,id_sesion_reserva,"
                + "id_usuario,medio_pago,monto,estado,id_venta,fecha_expiracion,fecha_creacion) "
                + "VALUES(?,?,4,'SES',?,'YAPE',50,?,?,CURRENT_TIMESTAMP,?)",
                referencia, "IDEM-" + referencia, idUsuario, estado, idVenta, LocalDateTime.parse(fechaHora));
    }

    int crearUsuario(String prefijo) {
        String correo = prefijo + "-" + UUID.randomUUID() + "@example.com";
        jdbc.update("INSERT INTO usuario(nombres,apellidos,correo,contrasena_hash) VALUES('Prueba','Comercial',?,?)",
                correo, encoder.encode(CLAVE));
        return jdbc.queryForObject("SELECT id_usuario FROM usuario WHERE correo = ?", Integer.class, correo);
    }

    /** Crea un empleado con el rol indicado y devuelve su id_empleado. */
    int crearEmpleado(String rol) {
        int id = crearUsuario(rol.toLowerCase());
        jdbc.update("INSERT INTO empleado(id_usuario,rol,id_agencia) VALUES(?,?,?)", id, rol,
                rol.equals("AGENCIA") ? 1L : null);
        return jdbc.queryForObject("SELECT id_empleado FROM empleado WHERE id_usuario = ?", Integer.class, id);
    }

    /** Crea un empleado con el rol indicado, inicia sesión en el Sistema Empresarial y devuelve su JWT. */
    String tokenDe(String rol) throws Exception {
        int empleado = crearEmpleado(rol);
        String correo = jdbc.queryForObject("SELECT u.correo FROM usuario u JOIN empleado e ON e.id_usuario = u.id_usuario "
                + "WHERE e.id_empleado = ?", String.class, empleado);
        String cuerpo = json.writeValueAsString(Map.of("correo", correo, "contrasena", CLAVE));
        HttpResponse<String> login = http.send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/auth/login-empresarial"))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(cuerpo)).build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, login.statusCode(), login.body());
        return json.readTree(login.body()).get("token").asText();
    }

    HttpResponse<String> pedir(String ruta, String token) throws Exception {
        HttpRequest.Builder peticion = HttpRequest.newBuilder(URI.create("http://localhost:" + port + ruta)).GET();
        if (token != null) {
            peticion.header("Authorization", "Bearer " + token);
        }
        return http.send(peticion.build(), HttpResponse.BodyHandlers.ofString());
    }
}
