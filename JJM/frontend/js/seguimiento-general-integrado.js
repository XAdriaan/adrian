(()=>{
'use strict';
document.addEventListener('DOMContentLoaded',async()=>{
 const sitio=document.getElementById('formulariosGrupo');if(!sitio)return;
 try{
 const u=await window.restaurarSesionPMO();
 const rol=String(u?.rol?.nombre||u?.rol||'').normalize('NFD').replace(/[\u0300-\u036f]/g,'').toLowerCase().trim();
 if(!['superadministrador','administrador','admin pmo','administrador pmo','admin_pmo','directivo escolar','directivo'].includes(rol))return;
 const panel=document.createElement('section');panel.className='school-card';panel.style.cssText='padding:24px;margin:20px 0;border:1px solid #416385;border-radius:18px;background:#142741';
 panel.innerHTML='<h2>Seguimiento general de todos los alumnos</h2><p>Consulta año y periodo, horas acumuladas, cartas, proyectos, tareas y los 26 cursos. Abre el seguimiento de cada alumno para ver su detalle.</p><button type="button" class="pmo-button" aria-expanded="false">Mostrar seguimiento general aquí</button> <a class="pmo-button secondary" href="supervision-escolar.html">Abrir en página completa ↗</a><div hidden></div>';
 sitio.before(panel);
 const boton=panel.querySelector('button'),contenido=panel.querySelector('div');
 boton.onclick=()=>{contenido.hidden=!contenido.hidden;boton.setAttribute('aria-expanded',String(!contenido.hidden));boton.textContent=contenido.hidden?'Mostrar seguimiento general aquí':'Ocultar seguimiento general';
 if(!contenido.hidden&&!contenido.firstChild){const frame=document.createElement('iframe');frame.src='supervision-escolar.html';frame.title='Seguimiento general: alumnos, horas, cartas, proyectos y cursos';frame.style.cssText='width:100%;height:850px;border:0;border-radius:12px;margin-top:20px;background:#0b172b';contenido.append(frame);}};
 }catch(_){}
});
})();
