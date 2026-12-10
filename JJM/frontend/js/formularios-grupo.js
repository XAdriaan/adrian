(()=>{
'use strict';
const urls={'21026IS':['qwxuUbe7C2','fz1LyrrAm3','wdDpMWSfcw'],'11026IS':['8f86w0qFpV','bbHc95efPU','tAZ8UmdJfH']};
const tipos=['FO-EST-02','FO-EST-07','FO-EST-08'];
const esc=s=>String(s??'').replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
const tiene=f=>f?.captura===true||Number(f?.captura)===1;
const estado=f=>tiene(f)?(f.estado==='Verificado'?'✓ Validado por administración':'✓ Entregado · pendiente de validación'):(f?.estado==='Verificado'?'Verificación anterior · sin captura':'Sin captura');
async function api(s='',d){
 const r=await fetch(window.apiUrl('/api/seguimiento-estadia/formularios'+s),d?{method:'PUT',headers:{'Content-Type':'application/json'},body:JSON.stringify(d)}:{});
 let v={};try{v=await r.json();}catch(_){}
 if(!r.ok)throw Error(v.mensaje||('No se pudo consultar el servidor (HTTP '+r.status+').'));
 return v;
}
document.addEventListener('DOMContentLoaded',()=>{
 const root=document.getElementById('formulariosGrupo');if(!root)return;
 let registros=[],consultado=false,filasRevision=[];
 root.innerHTML='<h2>Formularios UPT · Capturas de respuesta</h2><p>Abre los formularios de tu grupo y sube una captura de pantalla de que sí respondiste cada uno. Administración revisará tus capturas.</p><button class="pmo-button secondary" id="actualizarForm">Actualizar estados</button><a id="accesoRevisionForm" class="pmo-button" href="#revisionForm" hidden>Administración · Validar entregas</a><p id="mensajeForm" role="status"></p><div id="tarjetasForm"></div><div id="revisionForm"></div>';
 const mensaje=t=>root.querySelector('#mensajeForm').textContent=t;
 function pintar(){
 root.querySelector('#tarjetasForm').innerHTML=Object.entries(urls).map(([grupo,codigos])=>'<section aria-label="Grupo '+grupo+'"><h3>Grupo '+grupo+'</h3><div style="display:grid;grid-template-columns:repeat(auto-fit,minmax(min(100%,270px),1fr));gap:16px">'+tipos.map((tipo,i)=>{
 const f=registros.find(x=>x.grupo===grupo&&x.tipo===tipo),bloqueado=f?.estado==='Verificado',key=grupo+'/'+tipo;
 return '<article data-entregado="'+tiene(f)+'" style="background:'+(tiene(f)?'#123c32':'#142741')+';border:1px solid '+(tiene(f)?'#40d59a':'#416385')+';border-radius:16px;padding:20px;min-width:0"><h4>'+tipo+'</h4><p style="font-weight:700;color:'+(tiene(f)?'#8bffd0':'inherit')+'">'+esc(tiene(f)||consultado?estado(f):'Estado sin consultar')+'</p><a class="pmo-button" target="_blank" rel="noopener noreferrer" href="https://forms.cloud.microsoft/r/'+codigos[i]+'">Abrir formulario ↗</a><label style="display:block;margin:18px 0">Subir captura de pantalla de que sí respondió<input style="display:block;max-width:100%;margin-top:10px" type="file" accept="image/png,image/jpeg" data-captura="'+key+'" '+(bloqueado?'disabled':'')+'></label><p>PNG o JPG · máximo 3 MB</p><button class="pmo-button" data-subir="'+key+'" '+(bloqueado?'disabled':'')+'>Subir captura</button> '+(tiene(f)?'<button class="pmo-button secondary" data-ver="'+f.id_usuario+'/'+key+'">Ver captura</button>':'')+'</article>';
 }).join('')+'</div></section>').join('');
 }
 async function revisar(){
 const panel=root.querySelector('#revisionForm');
 panel.classList.add('revision-formularios');
 panel.innerHTML='<h3>Administración · Respuestas de alumnos</h3><p>Cargando respuestas…</p>';
 try{
 const d=await api('/todos'),filas=d.registros||[];filasRevision=filas;
 panel.innerHTML='<h3>Administración · Respuestas de alumnos</h3><p>'+filas.filter(tiene).length+' capturas recibidas · '+filas.filter(f=>tiene(f)&&f.estado==='Verificado').length+' verificadas</p><p>Entregado indica que se guardó la captura. Ábrela para revisar lo que envió el alumno y después pulsa Validar entrega.</p><label>Buscar alumno <input id="buscarFormulario" placeholder="Nombre del alumno"></label> <label>Grupo <select id="filtroGrupoForm"><option value="">Ambos grupos</option><option>21026IS</option><option>11026IS</option></select></label> <label>Estado <select id="filtroEstadoForm"><option value="">Todos</option><option value="respondido">Con captura</option><option value="pendiente">Sin captura</option><option value="verificado">Verificados</option></select></label><div style="overflow:auto"><table style="width:100%"><thead><tr><th>Alumno</th><th>Grupo</th><th>Formulario</th><th>Estado</th><th>Captura</th><th>Revisión</th></tr></thead><tbody>'+filas.map((f,i)=>'<tr data-fila="'+i+'"><td>'+esc(f.nombre)+'</td><td>'+esc(f.grupo||'Sin registrar')+'</td><td>'+esc(f.tipo||'Sin formularios registrados')+'</td><td>'+estado(f)+'</td><td>'+(tiene(f)?'<button class="pmo-button secondary" data-ver="'+f.id_usuario+'/'+f.grupo+'/'+f.tipo+'">Ver captura</button>':'Sin captura')+'</td><td>'+(tiene(f)?'<button class="pmo-button" data-revisar="'+i+'">'+(f.estado==='Verificado'?'Anular validación':'Validar entrega')+'</button>':'')+'</td></tr>').join('')+'</tbody></table></div>';
 const filtrar=()=>{const q=panel.querySelector('#buscarFormulario').value.toLowerCase(),g=panel.querySelector('#filtroGrupoForm').value,e=panel.querySelector('#filtroEstadoForm').value;panel.querySelectorAll('[data-fila]').forEach(tr=>{const f=filas[Number(tr.dataset.fila)];tr.hidden=!String(f.nombre||'').toLowerCase().includes(q)||(g&&f.grupo!==g)||(e==='respondido'&&!tiene(f))||(e==='pendiente'&&tiene(f))||(e==='verificado'&&(!tiene(f)||f.estado!=='Verificado'));});};
 ['buscarFormulario','filtroGrupoForm','filtroEstadoForm'].forEach(id=>panel.querySelector('#'+id).addEventListener('input',filtrar));
 panel.querySelectorAll('[data-revisar]').forEach(b=>b.onclick=async()=>{b.disabled=true;const f=filas[Number(b.dataset.revisar)];try{await api('',{idUsuario:String(f.id_usuario),grupo:f.grupo,tipo:f.tipo,estado:f.estado==='Verificado'?'Declarado':'Verificado'});await cargar();mensaje('Revisión guardada.');}catch(e){mensaje(e.message);}finally{b.disabled=false;}});
 }catch(e){panel.innerHTML='<h3>Administración · Respuestas de alumnos</h3><p role="alert">'+esc(e.message)+' Pulsa Actualizar estados para reintentar.</p>';}
 }
 async function cargar(){const d=await api();registros=d.registros||[];consultado=true;pintar();root.querySelector('#accesoRevisionForm').hidden=!d.puedeRevisar;if(d.puedeRevisar)await revisar();}
 async function actualizar(){mensaje('Consultando estados…');try{await cargar();mensaje('Estados actualizados.');}catch(e){mensaje(e.message+' Los enlaces de ambos grupos siguen disponibles. Pulsa Actualizar estados para reintentar.');}}
 root.querySelector('#actualizarForm').onclick=actualizar;
 root.addEventListener('click',async e=>{
 const subir=e.target.closest('[data-subir]'),ver=e.target.closest('[data-ver]');if(!subir&&!ver)return;
 const boton=subir||ver;boton.disabled=true;
 try{if(subir){
 const [grupo,tipo]=subir.dataset.subir.split('/'),f=root.querySelector('[data-captura="'+subir.dataset.subir+'"]').files[0];
 if(!f||!['image/png','image/jpeg'].includes(f.type)||!f.size||f.size>3145728)throw Error('Selecciona una captura PNG o JPG de hasta 3 MB.');
 const contenido=await new Promise((resolve,reject)=>{const lector=new FileReader();lector.onload=()=>resolve(String(lector.result).split(',')[1]);lector.onerror=()=>reject(Error('No se pudo leer la captura.'));lector.readAsDataURL(f);});
 const guardado=await api('/captura',{grupo,tipo,contenido});
 if(guardado.registro){registros=registros.filter(x=>x.grupo!==grupo||x.tipo!==tipo);registros.push(guardado.registro);pintar();}
 try{await cargar();mensaje('Captura guardada. Entregado · pendiente de validación.');}catch(error){mensaje('Tu captura se guardó, pero no se pudieron actualizar los estados. Pulsa Actualizar estados.');}
 }else{
 const r=await fetch(window.apiUrl('/api/seguimiento-estadia/formularios/captura/'+ver.dataset.ver));if(!r.ok)throw Error('No se pudo abrir la captura (HTTP '+r.status+').');
 const url=URL.createObjectURL(await r.blob()),dialogo=document.createElement('dialog');dialogo.style.cssText='max-width:95vw;max-height:90vh;background:#142741;color:white;border:1px solid #416385;border-radius:16px;padding:20px';
 const dato=filasRevision.find(f=>f.id_usuario+'/'+f.grupo+'/'+f.tipo===ver.dataset.ver),titulo=document.createElement('h3');
 titulo.textContent=dato?[dato.nombre,dato.grupo,dato.tipo].join(' · '):'Mi captura · '+ver.dataset.ver.split('/').slice(1).join(' · ');
 dialogo.append(titulo);
 if(dato){const validar=document.createElement('button');validar.className='pmo-button';validar.textContent=dato.estado==='Verificado'?'Anular validación':'Validar entrega';
 validar.onclick=async()=>{validar.disabled=true;try{await api('',{idUsuario:String(dato.id_usuario),grupo:dato.grupo,tipo:dato.tipo,estado:dato.estado==='Verificado'?'Declarado':'Verificado'});dialogo.close();await cargar();mensaje('Validación guardada.');}catch(error){mensaje(error.message);validar.disabled=false;}};dialogo.append(validar);}
 const cerrar=document.createElement('button');cerrar.textContent='Cerrar captura';cerrar.onclick=()=>dialogo.close();const imagen=document.createElement('img');imagen.src=url;imagen.alt='Captura de respuesta del formulario';imagen.style.cssText='display:block;max-width:85vw;max-height:75vh;object-fit:contain;margin-top:12px';dialogo.append(cerrar,imagen);document.body.append(dialogo);dialogo.addEventListener('close',()=>{URL.revokeObjectURL(url);dialogo.remove();},{once:true});dialogo.showModal();
 }}catch(error){mensaje(error.message);}finally{boton.disabled=false;}
 });
 pintar();actualizar();
});
})();
