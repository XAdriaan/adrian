package com.jjm.oficina.servicio;
import org.springframework.stereotype.Service;
import org.springframework.jdbc.core.JdbcTemplate;
import java.math.BigDecimal;
import java.util.*;
@Service
public class AvanceVerificadoService {
    private final JdbcTemplate db;
    public AvanceVerificadoService(JdbcTemplate db){this.db=db;}
    public static final String APROBADA="EXISTS(SELECT 1 FROM pmo_entregas_tareas e WHERE e.id_tarea=t.id_tarea AND e.id_proyecto=t.id_proyecto AND e.estado='Aprobada' AND NOT EXISTS(SELECT 1 FROM pmo_entregas_tareas n WHERE n.id_tarea=e.id_tarea AND n.id_usuario=e.id_usuario AND n.id>e.id))";
    public static final String PRESENTADA=APROBADA.replace("e.estado='Aprobada'", "e.estado IN ('Entregada','Aprobada')");
    public BigDecimal porcentaje(Integer proyecto){BigDecimal n=db.queryForObject("SELECT COALESCE(ROUND(100.0*SUM(CASE WHEN "+APROBADA+" THEN 1 ELSE 0 END)/NULLIF(COUNT(*),0),2),0) FROM tareas t WHERE t.id_proyecto=?",BigDecimal.class,proyecto);return n==null?BigDecimal.ZERO:n;}
    public List<Map<String,Object>> tareas(Integer proyecto){return db.queryForList("""
        SELECT t.id_tarea id,t.titulo,t.estado estadoRegistrado,t.fecha_limite fechaLimite,m.nombre_completo responsable,
        (SELECT rt.avance FROM pmo_reporte_tarea rt JOIN pmo_reportes_actividad r ON r.id=rt.id_reporte WHERE rt.id_tarea=t.id_tarea AND r.id_proyecto=t.id_proyecto ORDER BY r.fecha DESC,r.id DESC LIMIT 1) avanceDeclarado,
        """+"CASE WHEN "+APROBADA+" THEN 100 ELSE 0 END avanceAprobado, CASE WHEN "+APROBADA+" THEN 'Entrega aprobada' WHEN EXISTS(SELECT 1 FROM pmo_entregas_tareas e WHERE e.id_tarea=t.id_tarea AND e.estado='Entregada' AND NOT EXISTS(SELECT 1 FROM pmo_entregas_tareas n WHERE n.id_tarea=e.id_tarea AND n.id_usuario=e.id_usuario AND n.id>e.id)) THEN 'Por revisar' ELSE 'Sin entrega aprobada' END estado FROM tareas t LEFT JOIN miembros_equipo m ON m.id_miembro=t.id_miembro_asignado WHERE t.id_proyecto=? ORDER BY t.id_tarea",proyecto);}
}
