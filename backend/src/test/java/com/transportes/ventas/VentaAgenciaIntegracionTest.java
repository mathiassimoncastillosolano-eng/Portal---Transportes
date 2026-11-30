package com.transportes.ventas;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;

import com.transportes.RelojPruebaConfiguracion;
import com.transportes.RelojPruebaConfiguracion.RelojPrueba;
import com.transportes.viajes.servicios.TokenSesionServicio;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** HU-05 de punta a punta: JWT real → controlador → SQL en H2. Venta pendiente, pago, rechazo y reintento. */
@ActiveProfiles("test")
@Import(RelojPruebaConfiguracion.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "spring.datasource.url=jdbc:h2:mem:ventaagencia;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
    "spring.sql.init.schema-locations=classpath:schema-test.sql,classpath:schema-reserva-test.sql,"
            + "classpath:schema-compras-test.sql,classpath:schema-cambio-viaje-test.sql"
})
class VentaAgenciaIntegracionTest {

    static final String CLAVE = "ClaveVentaAgencia2026!";

    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;
    @Autowired RelojPrueba reloj;
    @Autowired PasswordEncoder encoder;
    @Autowired TokenSesionServicio tokens;
    final HttpClient http = HttpClient.newHttpClient();

    TokenSesionServicio.SesionReserva sesion;
    String jwtAgencia;
    String jwtGerente;
    String jwtCliente;

    @BeforeEach
    void preparar() throws Exception {
        reloj.fijar(LocalDateTime.of(2026, 10, 12, 10, 0)); // hoy: 12/10/2026 10:00 (Perú)
        for (String tabla : List.of("auditoria_pago", "postergacion", "comprobante", "pasaje", "pago", "operacion_pago",
                "venta", "empleado", "usuario", "viaje_asiento", "pasajero", "asiento", "viaje", "bus",
                "programacion_viaje", "ruta", "agencia", "tipo_bus", "ubicacion", "metodo_pago")) {
            jdbc.update("DELETE FROM " + tabla);
        }
        jdbc.update("INSERT INTO ubicacion(id_ubicacion,nombre,activa) OVERRIDING SYSTEM VALUE VALUES(1,'Lima',true),(2,'Cusco',true)");
        jdbc.update("INSERT INTO agencia(id_agencia,id_ubicacion,activa,nombre_agencia) "
                + "VALUES(1,1,true,'Ruta Libre - Lima'),(2,2,true,'Ruta Libre - Cusco')");
        jdbc.update("INSERT INTO ruta(id_ruta,id_agencia_origen,id_agencia_destino,activa) VALUES(1,1,2,true)");
        jdbc.update("INSERT INTO programacion_viaje(id_programacion,id_ruta,activa) VALUES(1,1,true)");
        jdbc.update("INSERT INTO tipo_bus(id_tipo_bus,nombre_tipo) OVERRIDING SYSTEM VALUE VALUES(1,'Bus Cama')");
        jdbc.update("INSERT INTO bus(id_bus,id_tipo_bus,activo) VALUES(1,1,true)");
        jdbc.update("INSERT INTO viaje(id_viaje,id_programacion,id_bus,fecha_salida,hora_salida,estado_viaje) "
                + "VALUES(8,1,1,DATE '2026-10-21',CAST('08:00:00' AS TIME),'PROGRAMADO')");
        for (String metodo : List.of("Efectivo", "Yape", "Tarjeta")) {
            jdbc.update("INSERT INTO metodo_pago(nombre_metodo) VALUES(?)", metodo);
        }
        // El agente reservó los asientos 4 (S/ 43.00) y 5 (S/ 55.00) del viaje 8.
        sesion = tokens.crear(8L);
        bloquear(4, "15A", "43.00");
        bloquear(5, "16A", "55.00");

        crearUsuario("cliente");
        jwtAgencia = tokenEmpleado("AGENCIA");
        jwtGerente = tokenEmpleado("GERENTE");
        jwtCliente = login("/api/auth/login", correo("cliente"));
    }

    // ---------- seguridad ----------

    @Test
    void soloElPersonalDeAgenciaPuedeVender() throws Exception {
        assertEquals(401, post("/api/ventas", null, cuerpoVenta("k-sec", 4, 5)).statusCode());
        assertEquals(403, post("/api/ventas", jwtGerente, cuerpoVenta("k-sec", 4, 5)).statusCode());
        assertEquals(403, post("/api/ventas", jwtCliente, cuerpoVenta("k-sec", 4, 5)).statusCode());
        assertEquals(403, get("/api/ventas/1/pagos", jwtGerente).statusCode());
    }

    // ---------- registrar la venta ----------

    @Test
    void registraLaVentaPendienteConUnPasajePorAsiento() throws Exception {
        var r = post("/api/ventas", jwtAgencia, cuerpoVenta("k-1", 4, 5));
        assertEquals(201, r.statusCode(), r.body());
        JsonNode v = json.readTree(r.body());
        assertEquals("PENDIENTE_PAGO", v.get("estadoVenta").asText());
        assertEquals(98.00, v.get("montoTotal").asDouble());
        assertEquals(2, v.get("pasajes").size());
        assertTrue(v.get("codigoVenta").asText().startsWith("RL-V-"));
        assertEquals("OCUPADO", estadoAsiento(4));
        assertEquals("OCUPADO", estadoAsiento(5));
        assertEquals("SE", jdbc.queryForObject("SELECT canal FROM venta", String.class));
        assertEquals(1, cuenta("SELECT COUNT(*) FROM venta WHERE id_empleado IS NOT NULL"));
        assertEquals(2, cuenta("SELECT COUNT(*) FROM pasaje"));
    }

    @Test
    void confirmarDosVecesNoDuplicaLaVenta() throws Exception {
        assertEquals(201, post("/api/ventas", jwtAgencia, cuerpoVenta("k-dup", 4, 5)).statusCode());
        var segunda = post("/api/ventas", jwtAgencia, cuerpoVenta("k-dup", 4, 5));
        assertEquals(200, segunda.statusCode(), segunda.body());
        assertTrue(json.readTree(segunda.body()).get("yaRegistrada").asBoolean());
        assertEquals(1, cuenta("SELECT COUNT(*) FROM venta"));
        assertEquals(2, cuenta("SELECT COUNT(*) FROM pasaje"));
    }

    @Test
    void siUnAsientoYaNoEstaLibreNoSeGuardaNadaYSeDiceCual() throws Exception {
        // Otro agente (o el Portal) se llevó el asiento 5 antes de confirmar.
        jdbc.update("UPDATE viaje_asiento SET estado_viaje_asiento='OCUPADO', token_bloqueo=NULL WHERE id_asiento=5");
        var r = post("/api/ventas", jwtAgencia, cuerpoVenta("k-perdido", 4, 5));
        assertEquals(409, r.statusCode(), r.body());
        assertEquals("ASIENTOS_NO_DISPONIBLES", json.readTree(r.body()).get("detalles").get(0).asText());
        assertEquals(0, cuenta("SELECT COUNT(*) FROM venta"));
        assertEquals(0, cuenta("SELECT COUNT(*) FROM pasaje"));
        assertEquals("BLOQUEADO_TEMPORAL", estadoAsiento(4)); // no se ocupó nada
    }

    // ---------- registrar el pago ----------

    @Test
    void elEfectivoQuedaAprobadoYLaVentaPagada() throws Exception {
        int venta = crearVenta("k-ef");
        var r = pagar(jwtAgencia, venta, "EFECTIVO", null, null, "p-ef-1");
        assertEquals(200, r.statusCode(), r.body());
        assertTrue(json.readTree(r.body()).get("pagada").asBoolean());
        assertEquals("PAGADA", estadoVenta(venta));
        assertEquals(1, cuenta("SELECT COUNT(*) FROM pago WHERE estado_pago='APROBADO'"));
        assertEquals(1, cuenta("SELECT COUNT(*) FROM auditoria_pago WHERE concepto='VENTA' AND resultado='APROBADO' "
                + "AND id_empleado IS NOT NULL"));
        assertEquals("OCUPADO", estadoAsiento(4));
    }

    @Test
    void unYapeRechazadoLiberaLosAsientosYSePuedeReintentarConTarjeta() throws Exception {
        int venta = crearVenta("k-rech");
        var rechazo = pagar(jwtAgencia, venta, "YAPE", "RECHAZADO", "P51", "p-rech-1");
        assertEquals(200, rechazo.statusCode(), rechazo.body());
        assertFalse(json.readTree(rechazo.body()).get("pagada").asBoolean());
        assertEquals("PENDIENTE_PAGO", estadoVenta(venta));
        assertEquals("DISPONIBLE", estadoAsiento(4));
        assertEquals("DISPONIBLE", estadoAsiento(5));
        assertEquals(0, cuenta("SELECT COUNT(*) FROM pasaje"));
        assertEquals(0, cuenta("SELECT COUNT(*) FROM pago"));
        assertEquals(1, cuenta("SELECT COUNT(*) FROM auditoria_pago WHERE resultado='RECHAZADO'"));

        var aprobado = pagar(jwtAgencia, venta, "TARJETA", "APROBADO", "OP-889", "p-rech-2");
        assertEquals(200, aprobado.statusCode(), aprobado.body());
        assertEquals("PAGADA", estadoVenta(venta));
        assertEquals("OCUPADO", estadoAsiento(4));
        assertEquals(2, cuenta("SELECT COUNT(*) FROM pasaje"));
        assertEquals(1, cuenta("SELECT COUNT(*) FROM pago"));
        assertEquals(2, cuenta("SELECT COUNT(*) FROM auditoria_pago"));
    }

    @Test
    void siElAsientoSeVendioEnElReintentoElPagoNoSeRegistra() throws Exception {
        int venta = crearVenta("k-lost");
        pagar(jwtAgencia, venta, "YAPE", "RECHAZADO", "P51", "p-lost-1");
        jdbc.update("UPDATE viaje_asiento SET estado_viaje_asiento='OCUPADO' WHERE id_asiento=5"); // lo tomó otro
        var r = pagar(jwtAgencia, venta, "EFECTIVO", null, null, "p-lost-2");
        assertEquals(409, r.statusCode(), r.body());
        assertEquals("PENDIENTE_PAGO", estadoVenta(venta));
        assertEquals(0, cuenta("SELECT COUNT(*) FROM pago"));
        assertEquals(1, cuenta("SELECT COUNT(*) FROM auditoria_pago")); // solo el rechazo anterior
    }

    @Test
    void unaVentaPagadaRechazaUnNuevoPago() throws Exception {
        int venta = crearVenta("k-pag");
        assertEquals(200, pagar(jwtAgencia, venta, "EFECTIVO", null, null, "p-pag-1").statusCode());
        var r = pagar(jwtAgencia, venta, "EFECTIVO", null, null, "p-pag-2");
        assertEquals(409, r.statusCode(), r.body());
        assertEquals("VENTA_YA_PAGADA", json.readTree(r.body()).get("detalles").get(0).asText());
        assertEquals(1, cuenta("SELECT COUNT(*) FROM auditoria_pago"));
    }

    @Test
    void elMismoIntentoReenviadoNoCobraDosVeces() throws Exception {
        int venta = crearVenta("k-idem");
        assertEquals(200, pagar(jwtAgencia, venta, "EFECTIVO", null, null, "p-idem").statusCode());
        var repetido = pagar(jwtAgencia, venta, "EFECTIVO", null, null, "p-idem");
        assertEquals(200, repetido.statusCode(), repetido.body());
        assertEquals(1, cuenta("SELECT COUNT(*) FROM pago"));
        assertEquals(1, cuenta("SELECT COUNT(*) FROM auditoria_pago"));
    }

    @Test
    void yapeSinCodigoDelPosSeRechaza() throws Exception {
        int venta = crearVenta("k-pos");
        var r = pagar(jwtAgencia, venta, "YAPE", "APROBADO", null, "p-pos");
        assertEquals(409, r.statusCode(), r.body());
        assertEquals("FALTA_CODIGO_POS", json.readTree(r.body()).get("detalles").get(0).asText());
        assertEquals(0, cuenta("SELECT COUNT(*) FROM auditoria_pago"));
    }

    // ---------- consultar estado e intentos ----------

    @Test
    void laConsultaMuestraElEstadoYTodosLosIntentos() throws Exception {
        int venta = crearVenta("k-con");
        pagar(jwtAgencia, venta, "YAPE", "RECHAZADO", "P51", "p-con-1");
        pagar(jwtAgencia, venta, "EFECTIVO", null, null, "p-con-2");
        var r = get("/api/ventas/" + venta + "/pagos", jwtAgencia);
        assertEquals(200, r.statusCode(), r.body());
        JsonNode e = json.readTree(r.body());
        assertEquals("PAGADA", e.get("estadoVenta").asText());
        assertEquals("APROBADO", e.get("estadoPago").asText());
        assertEquals(2, e.get("intentos").size());
        assertEquals("RECHAZADO", e.get("intentos").get(0).get("resultado").asText());
    }

    // ---------- ayudas ----------

    int crearVenta(String clave) throws Exception {
        var r = post("/api/ventas", jwtAgencia, cuerpoVenta(clave, 4, 5));
        assertEquals(201, r.statusCode(), r.body());
        return json.readTree(r.body()).get("idVenta").asInt();
    }

    String cuerpoVenta(String clave, int... asientos) throws Exception {
        List<Map<String, Object>> pasajeros = new ArrayList<>();
        for (int a : asientos) {
            Map<String, Object> p = new HashMap<>();
            p.put("idAsiento", a);
            p.put("tipoDocumento", "DNI");
            p.put("numeroDocumento", "4000000" + a);
            p.put("nombres", "ANA");
            p.put("apellidos", "LOPEZ " + (a == 4 ? "UNO" : "DOS"));
            p.put("fechaNacimiento", "1990-05-10");
            p.put("nroTelefono", "987654321");
            pasajeros.add(p);
        }
        return json.writeValueAsString(Map.of("idViaje", 8, "tokenSesion", sesion.tokenSesion(),
                "claveIdempotencia", clave, "pasajeros", pasajeros));
    }

    HttpResponse<String> pagar(String jwt, int venta, String metodo, String resultado, String codigo, String clave)
            throws Exception {
        Map<String, Object> cuerpo = new HashMap<>();
        cuerpo.put("metodo", metodo);
        cuerpo.put("resultado", resultado);
        cuerpo.put("numeroOperacion", codigo);
        cuerpo.put("claveIdempotencia", clave);
        return post("/api/ventas/" + venta + "/pagos", jwt, json.writeValueAsString(cuerpo));
    }

    int cuenta(String sql) {
        return jdbc.queryForObject(sql, Integer.class);
    }

    String estadoAsiento(int idAsiento) {
        return jdbc.queryForObject("SELECT estado_viaje_asiento FROM viaje_asiento WHERE id_asiento = ?",
                String.class, idAsiento);
    }

    String estadoVenta(int idVenta) {
        return jdbc.queryForObject("SELECT estado_venta FROM venta WHERE id_venta = ?", String.class, idVenta);
    }

    void bloquear(int id, String numero, String precio) {
        jdbc.update("INSERT INTO asiento(id_asiento,id_bus,numero_asiento) VALUES(?,1,?)", id, numero);
        jdbc.update("INSERT INTO viaje_asiento(id_viaje_asiento,id_viaje,precio,estado_viaje_asiento,id_asiento,"
                + "token_bloqueo,fecha_expiracion_bloqueo) VALUES(?,8,?,'BLOQUEADO_TEMPORAL',?,?,?)",
                id, new java.math.BigDecimal(precio), id, sesion.idSesion(), LocalDateTime.now().plusMinutes(10));
    }

    String correo(String alias) {
        return "venta-agencia-" + alias + "@example.com";
    }

    int crearUsuario(String alias) {
        jdbc.update("INSERT INTO usuario(nombres,apellidos,correo,contrasena_hash) VALUES('Prueba',?,?,?)",
                alias.toUpperCase(), correo(alias), encoder.encode(CLAVE));
        return jdbc.queryForObject("SELECT id_usuario FROM usuario WHERE correo = ?", Integer.class, correo(alias));
    }

    String tokenEmpleado(String rol) throws Exception {
        int id = crearUsuario(rol.toLowerCase());
        jdbc.update("INSERT INTO empleado(id_usuario,rol,id_agencia) VALUES(?,?,?)", id, rol,
                rol.equals("AGENCIA") ? 1L : null);
        return login("/api/auth/login-empresarial", correo(rol.toLowerCase()));
    }

    String login(String ruta, String correo) throws Exception {
        var r = http.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + ruta))
                .timeout(Duration.ofSeconds(20)).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(
                        Map.of("correo", correo, "contrasena", CLAVE)))).build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, r.statusCode(), r.body());
        return json.readTree(r.body()).get("token").asText();
    }

    HttpResponse<String> post(String ruta, String jwt, String cuerpo) throws Exception {
        var b = HttpRequest.newBuilder(URI.create("http://localhost:" + port + ruta))
                .timeout(Duration.ofSeconds(20)).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(cuerpo));
        if (jwt != null) b.header("Authorization", "Bearer " + jwt);
        return http.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    HttpResponse<String> get(String ruta, String jwt) throws Exception {
        var b = HttpRequest.newBuilder(URI.create("http://localhost:" + port + ruta))
                .timeout(Duration.ofSeconds(20)).GET();
        if (jwt != null) b.header("Authorization", "Bearer " + jwt);
        return http.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }
}