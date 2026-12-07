package com.jjm.oficina.controller;
import com.jjm.oficina.modelo.*;
import com.jjm.oficina.repositorio.UsuarioRepository;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;
import java.util.*;
import java.io.*;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import static org.junit.jupiter.api.Assertions.*;
class FormularioCapturasTest {
 final JdbcTemplate jdbc=mock(JdbcTemplate.class);
 final UsuarioRepository usuarios=mock(UsuarioRepository.class);
 final SeguimientoEstadiaController c=new SeguimientoEstadiaController(jdbc,usuarios);
 @BeforeEach void setup(){Rol r=new Rol();r.setNombre("Alumno");Usuario u=new Usuario();u.setId(7);u.setEstado("Activo");u.setRol(r);when(usuarios.findById(7)).thenReturn(Optional.of(u));}
 Map<String,String> datos() throws Exception {var out=new ByteArrayOutputStream();ImageIO.write(new BufferedImage(2,2,BufferedImage.TYPE_INT_RGB),"png",out);return Map.of("grupo","21026IS","tipo","FO-EST-07","contenido",Base64.getEncoder().encodeToString(out.toByteArray()),"idUsuario","99");}
 @Test void guardaParaUsuarioAutenticado() throws Exception {
 assertEquals(200,c.subirCaptura(7,datos()).getStatusCode().value());
 verify(jdbc).update(startsWith("INSERT INTO pmo_formularios_capturas"),eq(7),eq("21026IS"),eq("FO-EST-07"),any(byte[].class),eq("image/png"));
 verify(jdbc).update(startsWith("UPDATE pmo_formularios_grupo"),eq(7),eq("21026IS"),eq("FO-EST-07"));
 }
 @Test void rechazaImagenFalsa(){assertEquals(400,c.subirCaptura(7,Map.of("grupo","21026IS","tipo","FO-EST-02","contenido","PHNjcmlwdD4=")).getStatusCode().value());verifyNoInteractions(jdbc);}
 @Test void rechazaTamano(){assertEquals(400,c.subirCaptura(7,Map.of("grupo","21026IS","tipo","FO-EST-02","contenido","A".repeat(4194305))).getStatusCode().value());verifyNoInteractions(jdbc);}
 @Test void protegeVerificada() throws Exception {when(jdbc.queryForList(contains("FOR UPDATE"),eq(7),eq("21026IS"),eq("FO-EST-07"))).thenReturn(List.of(Map.of("estado","Verificado")));assertEquals(409,c.subirCaptura(7,datos()).getStatusCode().value());verify(jdbc,never()).update(startsWith("INSERT INTO pmo_formularios_capturas"),any(),any(),any(),any(),any());}
 @Test void otroAlumnoNoPuedeLeer(){assertEquals(403,c.verCaptura(8,"21026IS","FO-EST-07",7).getStatusCode().value());verifyNoInteractions(jdbc);}
 @Test void propietarioPuedeLeer(){byte[] contenido={1,2,3};when(jdbc.queryForList(startsWith("SELECT contenido"),eq(7),eq("21026IS"),eq("FO-EST-07"))).thenReturn(List.of(Map.of("contenido",contenido,"mime","image/png")));var r=c.verCaptura(7,"21026IS","FO-EST-07",7);assertEquals(200,r.getStatusCode().value());assertArrayEquals(contenido,(byte[])r.getBody());assertEquals("no-store",r.getHeaders().getFirst("Cache-Control"));}
 @Test void sinSesion(){assertEquals(401,c.verCaptura(7,"21026IS","FO-EST-07",null).getStatusCode().value());verifyNoInteractions(jdbc);}

 @Test void declararSinCapturaNoCuentaComoRespuesta(){
 when(usuarios.existsById(7)).thenReturn(true);
 assertEquals(400,c.guardarFormulario(7,Map.of("grupo","21026IS","tipo","FO-EST-02","estado","Declarado","evidencia","texto antiguo")).getStatusCode().value());
 verify(jdbc,never()).update(startsWith("INSERT INTO pmo_formularios_grupo"),any(),any(),any(),any(),any(),any());
 }
 @Test void adminVerificaConCapturaSinReferencia(){
 Usuario u=usuarios.findById(7).orElseThrow();u.getRol().setNombre("Administrador");
 when(usuarios.existsById(9)).thenReturn(true);
 when(jdbc.queryForList(startsWith("SELECT id_usuario FROM pmo_formularios_capturas"),eq(9),eq("11026IS"),eq("FO-EST-08"))).thenReturn(List.of(Map.of("id_usuario",9)));
 assertEquals(200,c.guardarFormulario(7,Map.of("idUsuario","9","grupo","11026IS","tipo","FO-EST-08","estado","Verificado")).getStatusCode().value());
 verify(jdbc).update(startsWith("INSERT INTO pmo_formularios_grupo"),eq(9),eq("11026IS"),eq("FO-EST-08"),eq("Verificado"),eq("Captura de respuesta adjunta"),eq(7));
 }

 @Test void listadoSerializaFechaYCaptura() throws Exception {
 when(jdbc.queryForList(contains("SELECT f.*"),eq(7))).thenReturn(List.of(Map.of("id_usuario",7,"grupo","21026IS","tipo","FO-EST-02","actualizado",java.sql.Timestamp.valueOf("2026-12-03 12:00:00"),"captura",1)));
 org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup(c).build()
 .perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/seguimiento-estadia/formularios").header("X-Usuario-Id","7"))
 .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());
 }

 @Test void consultasAlumnoYAdministradorComparanConMismaCollation(){
 c.formularios(7);
 verify(jdbc).queryForList(contains("c.grupo COLLATE utf8mb4_unicode_ci=f.grupo COLLATE utf8mb4_unicode_ci AND c.tipo COLLATE utf8mb4_unicode_ci=f.tipo COLLATE utf8mb4_unicode_ci"),eq(7));
 usuarios.findById(7).orElseThrow().getRol().setNombre("Administrador");
 c.todosFormularios(7);
 verify(jdbc).queryForList(contains("c.grupo COLLATE utf8mb4_unicode_ci=f.grupo COLLATE utf8mb4_unicode_ci AND c.tipo COLLATE utf8mb4_unicode_ci=f.tipo COLLATE utf8mb4_unicode_ci"));
 }
}
