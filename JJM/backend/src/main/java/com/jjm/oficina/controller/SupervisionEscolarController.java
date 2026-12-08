package com.jjm.oficina.controller;



import com.jjm.oficina.modelo.Usuario;

import com.jjm.oficina.repositorio.UsuarioRepository;

import com.jjm.oficina.servicio.PermisosService;

import org.springframework.http.*;

import org.springframework.jdbc.core.JdbcTemplate;

import org.springframework.web.bind.annotation.*;

import tools.jackson.core.type.TypeReference;

import tools.jackson.databind.ObjectMapper;



import java.nio.charset.StandardCharsets;

import java.text.Normalizer;

import java.util.*;



/** Consulta escolar. No expone operaciones para cambiar expedientes o permisos. */

@RestController

@RequestMapping("/api/supervision-escolar")

public class SupervisionEscolarController {

    private final JdbcTemplate jdbc;

    private final UsuarioRepository usuarios;

    private final PermisosService permisos;

    private final ObjectMapper mapper;



    public SupervisionEscolarController(JdbcTemplate jdbc, UsuarioRepository usuarios,

                                       PermisosService permisos, ObjectMapper mapper) {

        this.jdbc = jdbc; this.usuarios = usuarios; this.permisos = permisos; this.mapper = mapper;

    }



    @jakarta.annotation.PostConstruct public void prepararRegularizaciones(){
        jdbc.execute("CREATE TABLE IF NOT EXISTS pmo_regularizacion_escolar (id_usuario INT PRIMARY KEY,horas DECIMAL(10,2) NULL,motivo VARCHAR(500) NOT NULL,fecha DATETIME NOT NULL) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4");
        var alumnos=jdbc.queryForList("SELECT id_usuario,CONCAT_WS(' ',nombre,apellido_paterno,apellido_materno) nombre FROM usuarios");
        for(String nombre:List.of("Jonathan Adrian Flores Morales","Adrian Villegas Sierra","Joshua Misael Angel Zamora","Edgar Ivan Castañeda Juarez","Rodrigo Perez Tapia")){
            var coincidencias=alumnos.stream().filter(a->claveRegularizacion(nombre).equals(claveRegularizacion(String.valueOf(a.get("nombre"))))).toList();
            if(coincidencias.size()==1)jdbc.update("INSERT IGNORE INTO pmo_regularizacion_escolar(id_usuario,horas,motivo,fecha) VALUES(?,?,?,NOW())",coincidencias.getFirst().get("id_usuario"),nombre.equals("Adrian Villegas Sierra")?600:null,"Finalización administrativa solicitada el 7 de diciembre de 2026: cartas, 26 cursos y tareas. No sustituye archivos de evidencia.");
        }
    }
    private static String claveRegularizacion(String nombre){
        String n=Normalizer.normalize(nombre,Normalizer.Form.NFD).replaceAll("\\p{M}","").toLowerCase(Locale.ROOT);
        return Arrays.stream(n.trim().split("\\s+")).sorted().collect(java.util.stream.Collectors.joining(" "));
    }
    private Map<String,Object> regularizar(Map<String,Object> alumno){
        var salida=new LinkedHashMap<String,Object>(alumno);
        var filas=jdbc.queryForList("SELECT horas,motivo,fecha FROM pmo_regularizacion_escolar WHERE id_usuario=?",alumno.get("idUsuario"));
        if(!filas.isEmpty()){
            salida.put("validacionAdministrativa",true);salida.put("motivoValidacion",filas.getFirst().get("motivo"));
            salida.put("cursosCompletados",26);salida.put("totalCursos",26);
            if(filas.getFirst().get("horas")!=null){salida.put("horasRegistradas",salida.get("horasAcumuladas"));salida.put("horasAcumuladas",filas.getFirst().get("horas"));}
        }
        return salida;
    }

    @GetMapping

    public ResponseEntity<?> listar(@RequestHeader(value="X-Usuario-Id", required=false) Integer id) {

        ResponseEntity<?> rechazo = comprobarAcceso(id);

        if (rechazo != null) return rechazo;

        List<Map<String,Object>> alumnos = jdbc.queryForList(consultaAlumnos()

                + " ORDER BY u.nombre, u.apellido_paterno, u.id_usuario").stream()

                .filter(this::esAlumno).map(this::regularizar).toList();

        return ResponseEntity.ok(Map.of("estado", "correcto", "alumnos", alumnos));

    }



    @GetMapping("/alumnos/{idAlumno}")

    public ResponseEntity<?> expediente(@PathVariable Integer idAlumno,

                        @RequestHeader(value="X-Usuario-Id", required=false) Integer id) {

        ResponseEntity<?> rechazo = comprobarAcceso(id);

        if (rechazo != null) return rechazo;

        Map<String,Object> alumno = buscarAlumno(idAlumno);

        if (alumno == null) return error(HttpStatus.NOT_FOUND, "No se encontró el alumno.");

        List<Map<String,Object>> documentos = jdbc.queryForList("""

                SELECT id_documento AS id, tipo_documento AS tipoDocumento,

                       nombre_archivo AS nombreArchivo, estado, observaciones,

                       fecha_subida AS fechaSubida

                FROM documentos_usuario WHERE id_usuario=?

                ORDER BY fecha_subida DESC, id_documento DESC

                """, idAlumno);

        List<Map<String,Object>> cursos = jdbc.queryForList(

                "SELECT detalle_json AS detalleJson FROM progreso_cursos_usuario WHERE id_usuario=?", idAlumno);

        List<Map<String,Object>> certificados = cursos.isEmpty() ? List.of()

                : leerCertificados(cursos.getFirst().get("detalleJson"));

        var tareas = jdbc.queryForList("""
                SELECT DISTINCT p.nombre proyecto,t.id_tarea idTarea,t.titulo,
                (SELECT e.estado FROM pmo_entregas_tareas e WHERE e.id_tarea=t.id_tarea AND e.id_usuario=? ORDER BY e.id DESC LIMIT 1) entrega
                FROM miembros_proyecto mp JOIN miembros_equipo m ON m.id_miembro=mp.id_miembro
                JOIN proyectos p ON p.id_proyecto=mp.id_proyecto
                LEFT JOIN tareas t ON t.id_proyecto=p.id_proyecto AND (t.id_miembro_asignado=m.id_miembro OR t.id_miembro_asignado IS NULL)
                WHERE m.id_usuario=? ORDER BY p.nombre,t.id_tarea
                """,idAlumno,idAlumno);

        return ResponseEntity.ok(Map.of("estado", "correcto", "alumno", alumno,

                "documentos", documentos, "certificados", certificados, "tareas", tareas));

    }



    @GetMapping("/alumnos/{idAlumno}/actividad")

    public ResponseEntity<?> actividad(@PathVariable Integer idAlumno, @RequestParam String mes,

            @RequestHeader(value="X-Usuario-Id",required=false) Integer id) {

        ResponseEntity<?> rechazo=comprobarAcceso(id);if(rechazo!=null)return rechazo;

        if(buscarAlumno(idAlumno)==null)return error(HttpStatus.NOT_FOUND,"No se encontró el alumno.");

        java.time.YearMonth periodo;

        try{periodo=java.time.YearMonth.parse(mes);}catch(Exception e){return error(HttpStatus.BAD_REQUEST,"Elige un mes válido.");}

        var desde=periodo.atDay(1);var hasta=periodo.plusMonths(1).atDay(1);

        var entregas=jdbc.queryForList("SELECT e.entregado fecha,e.estado,t.titulo detalle,p.nombre proyecto FROM pmo_entregas_tareas e JOIN tareas t ON t.id_tarea=e.id_tarea JOIN proyectos p ON p.id_proyecto=e.id_proyecto WHERE e.id_usuario=? AND e.entregado>=? AND e.entregado<? ORDER BY e.entregado DESC LIMIT 501",idAlumno,desde,hasta);

        var reportes=jdbc.queryForList("SELECT r.fecha,r.estado,r.actividad detalle,r.resultado,p.nombre proyecto FROM pmo_reportes_actividad r JOIN proyectos p ON p.id_proyecto=r.id_proyecto WHERE r.id_usuario=? AND r.fecha>=? AND r.fecha<? ORDER BY r.fecha DESC LIMIT 501",idAlumno,desde,hasta);

        var asistencia=jdbc.queryForList("SELECT h.fecha,h.estado_validacion estado,h.horas_trabajadas horas FROM registros_horas h JOIN miembros_equipo m ON m.id_miembro=h.id_miembro WHERE m.id_usuario=? AND h.fecha>=? AND h.fecha<? ORDER BY h.fecha DESC LIMIT 501",idAlumno,desde,hasta);

        var mensuales=jdbc.queryForList("SELECT r.actualizado fecha,r.estado,r.actividades detalle,r.resultados resultado FROM pmo_dual_mensuales r JOIN pmo_dual d ON d.id=r.dual_id WHERE d.alumno=? AND r.mes=? ORDER BY r.actualizado DESC LIMIT 501",idAlumno,mes);
        return ResponseEntity.ok(Map.of("entregas",entregas,"reportes",reportes,"asistencia",asistencia,"mensuales",mensuales,"mes",mes));

    }



    @GetMapping("/documentos/{idDocumento}")

    public ResponseEntity<?> descargar(@PathVariable Integer idDocumento,

                        @RequestHeader(value="X-Usuario-Id", required=false) Integer id) {

        ResponseEntity<?> rechazo = comprobarAcceso(id);

        if (rechazo != null) return rechazo;

        List<Map<String,Object>> filas = jdbc.queryForList("""

                SELECT id_usuario AS idUsuario, nombre_archivo AS nombreArchivo,

                       archivo_base64 AS archivoBase64

                FROM documentos_usuario WHERE id_documento=?

                """, idDocumento);

        if (filas.isEmpty()) return error(HttpStatus.NOT_FOUND, "No se encontró el documento.");

        Map<String,Object> fila = filas.getFirst();

        if (!(fila.get("idUsuario") instanceof Number usuario)

                || buscarAlumno(usuario.intValue()) == null)

            return error(HttpStatus.NOT_FOUND, "No se encontró el documento del alumno.");

        String archivo = Objects.toString(fila.get("archivoBase64"), "");

        if (archivo.startsWith("data:")) archivo = archivo.substring(archivo.indexOf(',') + 1);

        if (archivo.isBlank()) return error(HttpStatus.NOT_FOUND, "El documento no tiene un archivo disponible.");

        try {

            byte[] datos = Base64.getDecoder().decode(archivo);

            String nombre = Objects.toString(fila.get("nombreArchivo"), "documento.pdf")

                    .replaceAll("[\\r\\n]", "");

            return ResponseEntity.ok().contentType(nombre.toLowerCase(Locale.ROOT).endsWith(".pdf")

                            ? MediaType.APPLICATION_PDF : MediaType.APPLICATION_OCTET_STREAM)

                    .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()

                            .filename(nombre, StandardCharsets.UTF_8).build().toString())

                    .header(HttpHeaders.CACHE_CONTROL, "no-store")

                    .header("X-Content-Type-Options", "nosniff").body(datos);

        } catch (IllegalArgumentException ex) {

            return error(HttpStatus.UNPROCESSABLE_ENTITY, "El archivo guardado no se pudo leer.");

        }

    }



    private ResponseEntity<?> comprobarAcceso(Integer id) {

        Usuario usuario = id == null ? null : usuarios.findById(id).orElse(null);

        if (usuario == null) return error(HttpStatus.UNAUTHORIZED, "No se encontró una sesión activa.");

        if (!"Activo".equalsIgnoreCase(usuario.getEstado())) return error(HttpStatus.FORBIDDEN,"La cuenta está inactiva.");
        if (!PermisosService.esDirectivoEscolar(usuario) && !permisos.esSuperadministrador(usuario)

                && !permisos.esAdministradorBase(usuario))

            return error(HttpStatus.FORBIDDEN, "Esta vista está reservada a la dirección escolar y la administración.");

        return null;

    }



    private Map<String,Object> buscarAlumno(Integer id) {

        return jdbc.queryForList(consultaAlumnos() + " WHERE u.id_usuario=?", id).stream()

                .filter(this::esAlumno).map(this::regularizar).findFirst().orElse(null);

    }



    private String consultaAlumnos() {

        return """

                SELECT u.id_usuario AS idUsuario,

                       CONCAT_WS(' ', u.nombre, u.apellido_paterno, u.apellido_materno) AS nombre,

                       u.correo, u.estado, r.nombre AS rol,

                       a.matricula, a.universidad, a.carrera, a.cuatrimestre,

                       a.periodo_estadia AS periodoEstadia, a.fecha_inicio AS fechaInicio,

                       a.fecha_fin AS fechaFin,

                       COALESCE(p.total_cursos, 26) AS totalCursos,

                       COALESCE(p.cursos_completados, 0) AS cursosCompletados,

                       COALESCE(p.porcentaje, 0) AS porcentajeCursos,

                       (SELECT COUNT(*) FROM documentos_usuario d WHERE d.id_usuario=u.id_usuario) AS totalDocumentos,
                       (SELECT COALESCE(SUM(h.horas_trabajadas),0) FROM registros_horas h JOIN miembros_equipo mh ON mh.id_miembro=h.id_miembro WHERE mh.id_usuario=u.id_usuario) AS horasAcumuladas

                FROM usuarios u LEFT JOIN roles r ON r.id_rol=u.id_rol

                LEFT JOIN datos_academicos_usuario a ON a.id_usuario=u.id_usuario

                LEFT JOIN progreso_cursos_usuario p ON p.id_usuario=u.id_usuario

                """;

    }



    private boolean esAlumno(Map<String,Object> fila) {

        String rol = Normalizer.normalize(Objects.toString(fila.get("rol"), ""), Normalizer.Form.NFD)

                .replaceAll("\\p{M}", "").trim().toLowerCase(Locale.ROOT);

        if (Set.of("superadministrador", "administrador", "admin pmo", "admin_pmo", "administrador pmo",

                "directivo escolar", "directivo", "director", "asesor academico", "asesor empresarial",

                "asesor de empresa", "cliente", "consulta", "usuario de consulta", "enlace universidad",

                "enlace de universidad", "enlace empresa", "enlace de empresa").contains(rol)) return false;

        return Set.of("colaborador", "alumno", "alumna", "estudiante", "estudiante pmo").contains(rol)

                || tieneTexto(fila.get("matricula")) || tieneTexto(fila.get("universidad"));

    }



    private boolean tieneTexto(Object valor) { return valor != null && !valor.toString().isBlank(); }



    private List<Map<String,Object>> leerCertificados(Object valor) {

        if (!tieneTexto(valor)) return List.of();

        List<Map<String,Object>> originales = mapper.readValue(valor.toString(), new TypeReference<>() {});

        return originales.stream().filter(Objects::nonNull).map(certificado -> {

            Map<String,Object> limpio = new LinkedHashMap<>();

            for (String clave : List.of("idCurso", "nombreCurso", "nombreArchivo", "fechaCompletado", "completado")) {

                if (certificado.containsKey(clave)) limpio.put(clave, certificado.get(clave));

            }

            return limpio;

        }).toList();

    }



    private ResponseEntity<?> error(HttpStatus estado, String mensaje) {

        return ResponseEntity.status(estado).body(Map.of("estado", "error", "mensaje", mensaje));

    }

}

