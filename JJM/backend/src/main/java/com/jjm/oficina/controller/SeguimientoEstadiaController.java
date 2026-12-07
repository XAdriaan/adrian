package com.jjm.oficina.controller;

import com.jjm.oficina.modelo.Usuario;
import com.jjm.oficina.repositorio.UsuarioRepository;
import jakarta.annotation.PostConstruct;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.*;

@RestController
@RequestMapping("/api/seguimiento-estadia")
@CrossOrigin(origins = "*")
public class SeguimientoEstadiaController {

    private final JdbcTemplate jdbc;
    private final UsuarioRepository usuarioRepository;

    public SeguimientoEstadiaController(JdbcTemplate jdbc, UsuarioRepository usuarioRepository) {
        this.jdbc = jdbc;
        this.usuarioRepository = usuarioRepository;
    }

    @PostConstruct
    public void prepararEstructura() {
        try {
            jdbc.execute("""
                    CREATE TABLE IF NOT EXISTS seguimiento_formularios_estadia (
                        id_seguimiento INT NOT NULL AUTO_INCREMENT,
                        id_usuario INT NOT NULL,
                        id_asesor_empresarial INT NULL,
                        url_empresa VARCHAR(1000) NULL,
                        url_satisfaccion VARCHAR(1000) NULL,
                        empresa_contestado TINYINT(1) NOT NULL DEFAULT 0,
                        empresa_fecha DATETIME NULL,
                        empresa_por INT NULL,
                        satisfaccion_contestado TINYINT(1) NOT NULL DEFAULT 0,
                        satisfaccion_fecha DATETIME NULL,
                        satisfaccion_por INT NULL,
                        fo_est_03_contestado TINYINT(1) NOT NULL DEFAULT 0,
                        fo_est_03_fecha DATETIME NULL,
                        fo_est_03_por INT NULL,
                        actualizado_en TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
                        PRIMARY KEY (id_seguimiento),
                        UNIQUE KEY uk_seguimiento_usuario (id_usuario)
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
                    """);

            agregarColumnaSiFalta("id_asesor_empresarial", "INT NULL");
            agregarColumnaSiFalta("url_empresa", "VARCHAR(1000) NULL");
            agregarColumnaSiFalta("url_satisfaccion", "VARCHAR(1000) NULL");
            agregarColumnaSiFalta("fo_est_03_contestado", "TINYINT(1) NOT NULL DEFAULT 0");
            agregarColumnaSiFalta("fo_est_03_fecha", "DATETIME NULL");
            agregarColumnaSiFalta("fo_est_03_por", "INT NULL");
        } catch (Exception ex) {
            // El módulo puede seguir consultando documentos aunque la cuenta de BD
            // no tenga privilegios ALTER. Se registra en stderr para diagnóstico.
            System.err.println("Seguimiento de estadía: no fue posible preparar columnas opcionales: " + ex.getMessage());
        }
    }

    @ExceptionHandler(org.springframework.dao.DataAccessException.class)
    public ResponseEntity<?> errorDatosFormularios(org.springframework.dao.DataAccessException ex) {
        String referencia=UUID.randomUUID().toString().substring(0,8);
        org.slf4j.LoggerFactory.getLogger(getClass()).error("Seguimiento de estadía. Referencia "+referencia,ex);
        return error(HttpStatus.INTERNAL_SERVER_ERROR,"No se pudieron consultar o guardar los datos. Referencia: "+referencia+". Administración puede localizarla en Runtime Logs.");
    }

    @PostConstruct public void prepararFormulariosGrupo(){
        jdbc.execute("CREATE TABLE IF NOT EXISTS pmo_formularios_grupo(id_usuario INT NOT NULL,grupo VARCHAR(10) NOT NULL,tipo VARCHAR(10) NOT NULL,estado VARCHAR(30) NOT NULL,evidencia VARCHAR(1000) NOT NULL,actualizado DATETIME NOT NULL,revisor INT NULL,PRIMARY KEY(id_usuario,grupo,tipo)) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci");
    }
    @PostConstruct public void prepararCapturasFormularios(){
        jdbc.execute("CREATE TABLE IF NOT EXISTS pmo_formularios_capturas(id_usuario INT NOT NULL,grupo VARCHAR(10) NOT NULL,tipo VARCHAR(10) NOT NULL,contenido MEDIUMBLOB NOT NULL,mime VARCHAR(30) NOT NULL,actualizado DATETIME NOT NULL,PRIMARY KEY(id_usuario,grupo,tipo)) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci");
    }
    @PutMapping("/formularios/captura") @Transactional
    public ResponseEntity<?> subirCaptura(@RequestHeader(value="X-Usuario-Id",required=false) Integer id,@RequestBody Map<String,String> d){
        Usuario u=obtenerUsuario(id);if(u==null||!"Activo".equalsIgnoreCase(u.getEstado()))return error(HttpStatus.UNAUTHORIZED,"Inicia sesión.");
        String grupo=d.get("grupo"),tipo=d.get("tipo"),base=Objects.toString(d.get("contenido"),"");
        if(!Set.of("21026IS","11026IS").contains(Objects.toString(grupo,""))||!Set.of("FO-EST-02","FO-EST-07","FO-EST-08").contains(Objects.toString(tipo,"")))return error(HttpStatus.BAD_REQUEST,"Grupo o formulario no válido.");
        if(base.length()>4194304)return error(HttpStatus.BAD_REQUEST,"La captura no debe superar 3 MB.");
        byte[] bytes;String mime;
        try{
            bytes=Base64.getDecoder().decode(base);if(bytes.length==0||bytes.length>3145728)throw new IllegalArgumentException();
            try(var entrada=javax.imageio.ImageIO.createImageInputStream(new java.io.ByteArrayInputStream(bytes))){
                var lectores=javax.imageio.ImageIO.getImageReaders(entrada);if(!lectores.hasNext())throw new IllegalArgumentException();
                var lector=lectores.next();try{lector.setInput(entrada);String formato=lector.getFormatName().toLowerCase(Locale.ROOT);
                    if(!Set.of("png","jpeg","jpg").contains(formato)||lector.getWidth(0)>8000||lector.getHeight(0)>8000||(long)lector.getWidth(0)*lector.getHeight(0)>20000000)throw new IllegalArgumentException();
                    mime=formato.equals("png")?"image/png":"image/jpeg";
                }finally{lector.dispose();}
            }
        }catch(Exception e){return error(HttpStatus.BAD_REQUEST,"Selecciona una captura PNG o JPG válida, de hasta 3 MB y 20 megapíxeles.");}
        jdbc.update("INSERT IGNORE INTO pmo_formularios_grupo(id_usuario,grupo,tipo,estado,evidencia,actualizado) VALUES(?,?,?,'Pendiente','',NOW())",id,grupo,tipo);
        var estados=jdbc.queryForList("SELECT estado FROM pmo_formularios_grupo WHERE id_usuario=? AND grupo=? AND tipo=? FOR UPDATE",id,grupo,tipo);
        if(estados.stream().anyMatch(f->"Verificado".equals(f.get("estado"))))return error(HttpStatus.CONFLICT,"La captura ya fue verificada. Solicita que administración anule la verificación para reemplazarla.");
        jdbc.update("INSERT INTO pmo_formularios_capturas(id_usuario,grupo,tipo,contenido,mime,actualizado) VALUES(?,?,?,?,?,NOW()) ON DUPLICATE KEY UPDATE contenido=VALUES(contenido),mime=VALUES(mime),actualizado=NOW()",id,grupo,tipo,bytes,mime);
        jdbc.update("UPDATE pmo_formularios_grupo SET estado='Declarado',evidencia=IF(evidencia='','Captura de respuesta adjunta',evidencia),actualizado=NOW(),revisor=NULL WHERE id_usuario=? AND grupo=? AND tipo=?",id,grupo,tipo);
        return ResponseEntity.ok(Map.of("mensaje","Captura guardada. Pendiente de verificación.","registro",Map.of("id_usuario",id,"grupo",grupo,"tipo",tipo,"captura",true,"estado","Declarado")));
    }
    @GetMapping("/formularios/captura/{alumno}/{grupo}/{tipo}")
    public ResponseEntity<?> verCaptura(@PathVariable Integer alumno,@PathVariable String grupo,@PathVariable String tipo,@RequestHeader(value="X-Usuario-Id",required=false) Integer id){
        Usuario u=obtenerUsuario(id);if(u==null||!"Activo".equalsIgnoreCase(u.getEstado()))return error(HttpStatus.UNAUTHORIZED,"Inicia sesión.");
        if(!Objects.equals(id,alumno)&&!esAdministrador(u))return error(HttpStatus.FORBIDDEN,"Esta captura pertenece a otro alumno.");
        var filas=jdbc.queryForList("SELECT contenido,mime FROM pmo_formularios_capturas WHERE id_usuario=? AND grupo=? AND tipo=?",alumno,grupo,tipo);
        if(filas.isEmpty())return error(HttpStatus.NOT_FOUND,"No hay captura adjunta.");
        return ResponseEntity.ok().header("Cache-Control","no-store").header("X-Content-Type-Options","nosniff").contentType(org.springframework.http.MediaType.parseMediaType(String.valueOf(filas.getFirst().get("mime")))).body(filas.getFirst().get("contenido"));
    }

    @GetMapping("/formularios") public ResponseEntity<?> formularios(@RequestHeader(value="X-Usuario-Id",required=false) Integer id){
        Usuario u=obtenerUsuario(id);if(u==null||!"Activo".equalsIgnoreCase(u.getEstado()))return error(HttpStatus.UNAUTHORIZED,"Inicia sesión.");
        return ResponseEntity.ok(Map.of("puedeRevisar",esAdministrador(u),"registros",jdbc.queryForList("SELECT f.*,EXISTS(SELECT 1 FROM pmo_formularios_capturas c WHERE c.id_usuario=f.id_usuario AND c.grupo COLLATE utf8mb4_unicode_ci=f.grupo COLLATE utf8mb4_unicode_ci AND c.tipo COLLATE utf8mb4_unicode_ci=f.tipo COLLATE utf8mb4_unicode_ci) captura FROM pmo_formularios_grupo f WHERE id_usuario=?",id)));
    }
    @GetMapping("/formularios/todos") public ResponseEntity<?> todosFormularios(@RequestHeader(value="X-Usuario-Id",required=false) Integer id){
        Usuario u=obtenerUsuario(id);if(u==null||!"Activo".equalsIgnoreCase(u.getEstado()))return error(HttpStatus.UNAUTHORIZED,"Inicia sesión.");
        if(!esAdministrador(u))return error(HttpStatus.FORBIDDEN,"Solo administración puede revisar los formularios.");
        return ResponseEntity.ok(Map.of("registros",jdbc.queryForList("SELECT u.id_usuario,CONCAT_WS(' ',u.nombre,u.apellido_paterno,u.apellido_materno) nombre,f.grupo,f.tipo,f.estado,f.evidencia,f.actualizado,EXISTS(SELECT 1 FROM pmo_formularios_capturas c WHERE c.id_usuario=f.id_usuario AND c.grupo COLLATE utf8mb4_unicode_ci=f.grupo COLLATE utf8mb4_unicode_ci AND c.tipo COLLATE utf8mb4_unicode_ci=f.tipo COLLATE utf8mb4_unicode_ci) captura FROM usuarios u JOIN roles r ON r.id_rol=u.id_rol LEFT JOIN pmo_formularios_grupo f ON f.id_usuario=u.id_usuario WHERE LOWER(r.nombre) IN ('alumno','alumna','estudiante','colaborador','estudiante pmo') ORDER BY nombre,f.grupo,f.tipo")));
    }
    @PutMapping("/formularios") public ResponseEntity<?> guardarFormulario(@RequestHeader(value="X-Usuario-Id",required=false) Integer id,@RequestBody Map<String,String> d){
        Usuario u=obtenerUsuario(id);if(u==null||!"Activo".equalsIgnoreCase(u.getEstado()))return error(HttpStatus.UNAUTHORIZED,"Inicia sesión.");
        String grupo=d.get("grupo"),tipo=d.get("tipo"),estado=d.get("estado"),evidencia=Objects.toString(d.get("evidencia"),"").trim();
        if(!Set.of("21026IS","11026IS").contains(Objects.toString(grupo,""))||!Set.of("FO-EST-02","FO-EST-07","FO-EST-08").contains(Objects.toString(tipo,"")))return error(HttpStatus.BAD_REQUEST,"Grupo o formato no válido.");
        Integer objetivo=id;boolean admin=esAdministrador(u);
        if(d.containsKey("idUsuario")){if(!admin)return error(HttpStatus.FORBIDDEN,"No puedes modificar otro alumno.");try{objetivo=Integer.valueOf(d.get("idUsuario"));}catch(Exception e){return error(HttpStatus.BAD_REQUEST,"Alumno no válido.");}}
        if(!usuarioRepository.existsById(objetivo))return error(HttpStatus.NOT_FOUND,"Alumno no encontrado.");
        if(!Set.of("Pendiente","Declarado","Verificado").contains(Objects.toString(estado,""))||(!admin&&"Verificado".equals(estado)))return error(HttpStatus.FORBIDDEN,"Estado no permitido.");
        if(!"Pendiente".equals(estado)){
            if(jdbc.queryForList("SELECT id_usuario FROM pmo_formularios_capturas WHERE id_usuario=? AND grupo=? AND tipo=?",objetivo,grupo,tipo).isEmpty())
                return error(HttpStatus.BAD_REQUEST,"Sube una captura de pantalla de que sí respondiste el formulario.");
            evidencia="Captura de respuesta adjunta";
        }
        if(!admin&&!jdbc.queryForList("SELECT id_usuario FROM pmo_formularios_grupo WHERE id_usuario=? AND grupo=? AND tipo=? AND estado='Verificado'",objetivo,grupo,tipo).isEmpty())return error(HttpStatus.CONFLICT,"Administración ya verificó el formulario.");
        jdbc.update("INSERT INTO pmo_formularios_grupo(id_usuario,grupo,tipo,estado,evidencia,actualizado,revisor) VALUES(?,?,?,?,?,NOW(),?) ON DUPLICATE KEY UPDATE estado=VALUES(estado),evidencia=VALUES(evidencia),actualizado=NOW(),revisor=VALUES(revisor)",objetivo,grupo,tipo,estado,evidencia,admin?id:null);
        return ResponseEntity.ok(Map.of("mensaje","Seguimiento guardado."));
    }

    @GetMapping
    public ResponseEntity<Map<String,Object>> listar(
            @RequestHeader(value="X-Usuario-Id",required=false) Integer idUsuario
    ) {
        Usuario activo = obtenerUsuario(idUsuario);
        if (activo == null) return error(HttpStatus.UNAUTHORIZED,"No se encontró una sesión activa.");
        if (!esAdministrador(activo)) return error(HttpStatus.FORBIDDEN,"Solo un administrador puede consultar el seguimiento de estadía.");

        List<Map<String,Object>> filas = jdbc.queryForList("""
                SELECT id_usuario AS idUsuario,
                       id_asesor_empresarial AS idAsesorEmpresarial,
                       url_empresa AS urlEmpresa,
                       url_satisfaccion AS urlSatisfaccion,
                       empresa_contestado AS empresa, empresa_fecha AS fechaEmpresa,
                       satisfaccion_contestado AS satisfaccion, satisfaccion_fecha AS fechaSatisfaccion,
                       fo_est_03_contestado AS foEst03, fo_est_03_fecha AS fechaFoEst03,
                       actualizado_en AS fechaActualizacion
                FROM seguimiento_formularios_estadia
                """);

        Map<String,Object> estados = new LinkedHashMap<>();
        for (Map<String,Object> fila : filas) {
            estados.put(String.valueOf(fila.get("idUsuario")), normalizar(fila));
        }

        Map<String,Object> respuesta = new LinkedHashMap<>();
        respuesta.put("estado", "correcto");
        respuesta.put("seguimientos", estados);
        respuesta.put("asesores", listarAsesores());
        return ResponseEntity.ok(respuesta);
    }

    /** Vista del colaborador. El id se obtiene del token y no del navegador. */
    @GetMapping("/mi-seguimiento")
    public ResponseEntity<Map<String,Object>> miSeguimiento(
            @RequestHeader(value="X-Usuario-Id",required=false) Integer idUsuario
    ) {
        Usuario activo = obtenerUsuario(idUsuario);
        if (activo == null) return error(HttpStatus.UNAUTHORIZED,"La sesión no existe o venció. Inicia sesión nuevamente.");
        return ResponseEntity.ok(construirDetalle(activo.getId()));
    }

    @GetMapping("/usuario/{idObjetivo}")
    public ResponseEntity<Map<String,Object>> detalleUsuario(
            @PathVariable Integer idObjetivo,
            @RequestHeader(value="X-Usuario-Id",required=false) Integer idUsuario
    ) {
        Usuario activo = obtenerUsuario(idUsuario);
        if (activo == null) return error(HttpStatus.UNAUTHORIZED,"No se encontró una sesión activa.");
        if (!esAdministrador(activo)) return error(HttpStatus.FORBIDDEN,"Solo un administrador puede consultar otro expediente de estadía.");
        if (!usuarioRepository.existsById(idObjetivo)) return error(HttpStatus.NOT_FOUND,"No se encontró el colaborador.");
        return ResponseEntity.ok(construirDetalle(idObjetivo));
    }

    @PutMapping("/usuario/{idObjetivo}")
    @Transactional
    public ResponseEntity<Map<String,Object>> guardar(
            @PathVariable Integer idObjetivo,
            @RequestHeader(value="X-Usuario-Id",required=false) Integer idUsuario,
            @RequestBody Map<String,Object> datos
    ) {
        Usuario activo = obtenerUsuario(idUsuario);
        if (activo == null) return error(HttpStatus.UNAUTHORIZED,"No se encontró una sesión activa.");
        if (!esAdministrador(activo)) return error(HttpStatus.FORBIDDEN,"Solo un administrador puede actualizar el seguimiento de estadía.");
        if (!usuarioRepository.existsById(idObjetivo)) return error(HttpStatus.NOT_FOUND,"No se encontró el colaborador.");

        boolean empresa = booleano(datos.get("empresa"));
        boolean satisfaccion = booleano(datos.get("satisfaccion"));
        boolean foEst03 = booleano(datos.get("foEst03"));
        Timestamp fechaEmpresa = empresa ? fecha(datos.get("fechaEmpresa")) : null;
        Timestamp fechaSatisfaccion = satisfaccion ? fecha(datos.get("fechaSatisfaccion")) : null;
        Timestamp fechaFoEst03 = foEst03 ? fecha(datos.get("fechaFoEst03")) : null;
        if (empresa && fechaEmpresa == null) fechaEmpresa = Timestamp.valueOf(LocalDateTime.now());
        if (satisfaccion && fechaSatisfaccion == null) fechaSatisfaccion = Timestamp.valueOf(LocalDateTime.now());
        if (foEst03 && fechaFoEst03 == null) fechaFoEst03 = Timestamp.valueOf(LocalDateTime.now());

        Integer idAsesor = entero(datos.get("idAsesorEmpresarial"));
        String urlEmpresa = texto(datos.get("urlEmpresa"));
        String urlSatisfaccion = texto(datos.get("urlSatisfaccion"));

        jdbc.update("""
                INSERT INTO seguimiento_formularios_estadia
                    (id_usuario,id_asesor_empresarial,url_empresa,url_satisfaccion,
                     empresa_contestado,empresa_fecha,empresa_por,
                     satisfaccion_contestado,satisfaccion_fecha,satisfaccion_por,
                     fo_est_03_contestado,fo_est_03_fecha,fo_est_03_por)
                VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?)
                ON DUPLICATE KEY UPDATE
                    id_asesor_empresarial=VALUES(id_asesor_empresarial),
                    url_empresa=VALUES(url_empresa),
                    url_satisfaccion=VALUES(url_satisfaccion),
                    empresa_contestado=VALUES(empresa_contestado),
                    empresa_fecha=VALUES(empresa_fecha),
                    empresa_por=VALUES(empresa_por),
                    satisfaccion_contestado=VALUES(satisfaccion_contestado),
                    satisfaccion_fecha=VALUES(satisfaccion_fecha),
                    satisfaccion_por=VALUES(satisfaccion_por),
                    fo_est_03_contestado=VALUES(fo_est_03_contestado),
                    fo_est_03_fecha=VALUES(fo_est_03_fecha),
                    fo_est_03_por=VALUES(fo_est_03_por)
                """,
                idObjetivo, idAsesor, urlEmpresa, urlSatisfaccion,
                empresa, fechaEmpresa, empresa ? activo.getId() : null,
                satisfaccion, fechaSatisfaccion, satisfaccion ? activo.getId() : null,
                foEst03, fechaFoEst03, foEst03 ? activo.getId() : null
        );

        Map<String,Object> respuesta = construirDetalle(idObjetivo);
        respuesta.put("mensaje", "Seguimiento actualizado correctamente.");
        return ResponseEntity.ok(respuesta);
    }

    private Map<String,Object> construirDetalle(Integer idUsuario) {
        Map<String,Object> seguimiento = obtenerSeguimiento(idUsuario);
        Map<String,Object> documentos = obtenerEstadoDocumental(idUsuario);

        Map<String,Object> respuesta = new LinkedHashMap<>();
        respuesta.put("estado", "correcto");
        respuesta.put("seguimiento", seguimiento);
        respuesta.put("documentos", documentos);
        return respuesta;
    }

    private Map<String,Object> obtenerSeguimiento(Integer idUsuario) {
        Map<String,Object> resultado = new LinkedHashMap<>();
        resultado.put("idUsuario", idUsuario);
        resultado.put("idAsesorEmpresarial", null);
        resultado.put("urlEmpresa", null);
        resultado.put("urlSatisfaccion", null);
        resultado.put("empresa", false);
        resultado.put("fechaEmpresa", null);
        resultado.put("satisfaccion", false);
        resultado.put("fechaSatisfaccion", null);
        resultado.put("foEst03", false);
        resultado.put("fechaFoEst03", null);

        List<Map<String,Object>> filas = jdbc.queryForList("""
                SELECT id_usuario AS idUsuario,
                       id_asesor_empresarial AS idAsesorEmpresarial,
                       url_empresa AS urlEmpresa,
                       url_satisfaccion AS urlSatisfaccion,
                       empresa_contestado AS empresa,
                       empresa_fecha AS fechaEmpresa,
                       satisfaccion_contestado AS satisfaccion,
                       satisfaccion_fecha AS fechaSatisfaccion,
                       fo_est_03_contestado AS foEst03,
                       fo_est_03_fecha AS fechaFoEst03,
                       actualizado_en AS fechaActualizacion
                FROM seguimiento_formularios_estadia
                WHERE id_usuario=?
                LIMIT 1
                """, idUsuario);

        if (!filas.isEmpty()) {
            resultado.putAll(normalizar(filas.get(0)));
        }

        Integer idAsesor = entero(resultado.get("idAsesorEmpresarial"));
        if (idAsesor != null) {
            List<Map<String,Object>> asesor = jdbc.queryForList("""
                    SELECT CONCAT_WS(' ', nombre, apellido_paterno, apellido_materno) AS nombre,
                           correo
                    FROM usuarios
                    WHERE id_usuario=?
                    LIMIT 1
                    """, idAsesor);
            if (!asesor.isEmpty()) {
                resultado.put("asesorNombre", asesor.get(0).get("nombre"));
                resultado.put("asesorCorreo", asesor.get(0).get("correo"));
            }
        }

        // Compatibilidad con expedientes anteriores que guardaban el asesor como texto.
        if (!resultado.containsKey("asesorNombre") || resultado.get("asesorNombre") == null) {
            List<Map<String,Object>> academicos = jdbc.queryForList("""
                    SELECT asesor_empresarial AS asesorEmpresarial
                    FROM datos_academicos_usuario
                    WHERE id_usuario=?
                    LIMIT 1
                    """, idUsuario);
            if (!academicos.isEmpty()) {
                Object nombre = academicos.get(0).get("asesorEmpresarial");
                if (nombre != null && !String.valueOf(nombre).isBlank()) {
                    resultado.put("asesorNombre", nombre);
                }
            }
        }

        return resultado;
    }

    private Map<String,Object> obtenerEstadoDocumental(Integer idUsuario) {
        List<Map<String,Object>> filas = jdbc.queryForList("""
                SELECT tipo_documento AS tipo, estado
                FROM documentos_usuario
                WHERE id_usuario=?
                """, idUsuario);

        boolean presentacion = false;
        boolean aceptacion = false;
        boolean termino = false;

        for (Map<String,Object> fila : filas) {
            String tipo = normalizarTexto(fila.get("tipo"));
            String estado = normalizarTexto(fila.get("estado"));
            boolean aprobado = estado.contains("acept") || estado.contains("liberad") || estado.contains("aprobad");
            if (!aprobado) continue;

            if (tipo.contains("presentacion")) presentacion = true;
            if (tipo.contains("aceptacion")) aceptacion = true;
            if (tipo.contains("termin") || tipo.contains("liberacion")) termino = true;
        }

        Map<String,Object> documentos = new LinkedHashMap<>();
        documentos.put("cartaPresentacion", presentacion);
        documentos.put("cartaAceptacion", aceptacion);
        documentos.put("cartaTermino", termino);
        documentos.put("completos", presentacion && aceptacion && termino);
        return documentos;
    }

    private List<Map<String,Object>> listarAsesores() {
        List<Map<String,Object>> salida = new ArrayList<>();
        try {
            List<Map<String,Object>> filas = jdbc.queryForList("""
                    SELECT DISTINCT u.id_usuario AS id,
                           CONCAT_WS(' ', u.nombre, u.apellido_paterno, u.apellido_materno) AS nombre,
                           u.correo
                    FROM usuarios u
                    LEFT JOIN roles r ON r.id_rol=u.id_rol
                    LEFT JOIN miembros_equipo m ON m.id_usuario=u.id_usuario
                    WHERE LOWER(COALESCE(r.nombre,'')) LIKE '%asesor%'
                       OR LOWER(COALESCE(m.rol,'')) LIKE '%asesor%'
                    ORDER BY nombre
                    """);
            salida.addAll(filas);
        } catch (Exception ignored) {
            // Si una instalación antigua no tiene una de las columnas, el selector queda vacío.
        }
        return salida;
    }

    private void agregarColumnaSiFalta(String columna, String definicion) {
        Integer existe = jdbc.queryForObject("""
                SELECT COUNT(*)
                FROM information_schema.COLUMNS
                WHERE TABLE_SCHEMA = DATABASE()
                  AND TABLE_NAME = 'seguimiento_formularios_estadia'
                  AND COLUMN_NAME = ?
                """, Integer.class, columna);

        if (existe != null && existe == 0) {
            jdbc.execute("ALTER TABLE seguimiento_formularios_estadia ADD COLUMN " + columna + " " + definicion);
        }
    }

    private Map<String,Object> normalizar(Map<String,Object> fila) {
        Map<String,Object> r = new LinkedHashMap<>(fila);
        r.put("empresa", booleano(r.get("empresa")));
        r.put("satisfaccion", booleano(r.get("satisfaccion")));
        r.put("foEst03", booleano(r.get("foEst03")));
        return r;
    }

    private boolean booleano(Object v) {
        if (v instanceof Boolean b) return b;
        if (v instanceof Number n) return n.intValue() != 0;
        return v != null && Boolean.parseBoolean(String.valueOf(v));
    }

    private Timestamp fecha(Object v) {
        if (v == null || String.valueOf(v).isBlank()) return null;
        try {
            return Timestamp.from(java.time.Instant.parse(String.valueOf(v)));
        } catch (Exception e) {
            try {
                String valor = String.valueOf(v).replace("T", " ").replace("Z", "");
                if (valor.length() > 19) valor = valor.substring(0, 19);
                return Timestamp.valueOf(valor);
            } catch (Exception ignored) {
                return null;
            }
        }
    }

    private Integer entero(Object v) {
        if (v == null || String.valueOf(v).isBlank()) return null;
        if (v instanceof Number n) return n.intValue();
        try { return Integer.valueOf(String.valueOf(v)); }
        catch (Exception ignored) { return null; }
    }

    private String texto(Object v) {
        if (v == null) return null;
        String s = String.valueOf(v).trim();
        return s.isEmpty() ? null : s;
    }

    private String normalizarTexto(Object v) {
        String s = String.valueOf(v == null ? "" : v).trim().toLowerCase(Locale.ROOT);
        return java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "");
    }

    private Usuario obtenerUsuario(Integer id) {
        return id == null ? null : usuarioRepository.findById(id).orElse(null);
    }

    private boolean esAdministrador(Usuario u) {
        if (u == null || u.getRol() == null || u.getRol().getNombre() == null) return false;
        String r = normalizarTexto(u.getRol().getNombre());
        return Set.of("superadministrador", "administrador", "admin pmo", "administrador pmo", "admin_pmo").contains(r);
    }

    private ResponseEntity<Map<String,Object>> error(HttpStatus s,String m) {
        Map<String,Object> r = new LinkedHashMap<>();
        r.put("estado","error");
        r.put("mensaje",m);
        return ResponseEntity.status(s).body(r);
    }
}
