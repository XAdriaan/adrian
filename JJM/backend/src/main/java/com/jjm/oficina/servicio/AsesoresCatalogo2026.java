package com.jjm.oficina.servicio;
import java.util.*;
/** Nombres de la columna Asesor del PDF v06. Los alumnos en rojo no son asesores. */
public final class AsesoresCatalogo2026 {
    private static final String E="Dr. Esiquio Martin Gutiérrez Armenta",M="Ing. Miguel Ángel Hernández Herrera",A="Dr. Marco Antonio Gutiérrez Villegas",N="M. en C. Minerva del Mar Gutiérrez Armenta",C="Dr. Carlos Ramírez",P="Psic. Angélica López Tapia";
    public static List<String> nombres(String codigo){return switch(Objects.toString(codigo,"")){
        case "JJM-SD26-01","JJM-SD26-02-C","JJM-SD26-05-B","JJM-SD26-07","JJM-SD26-11","JJM-SD26-14"->List.of(E);
        case "JJM-SD26-02-A","JJM-SD26-04-A","JJM-SD26-05-C","JJM-SD26-08"->List.of(M);
        case "JJM-SD26-02-B","JJM-SD26-04-C","JJM-SD26-10","JJM-SD26-13","JJM-SD26-AIKOI"->List.of(A);
        case "JJM-SD26-03-A","JJM-SD26-04-B","JJM-SD26-09","JJM-SD26-12","JJM-SD26-15"->List.of(N);
        case "JJM-SD26-03-B"->List.of(P);case "JJM-SD26-05-A"->List.of(C);
        case "JJM-SD26-02"->List.of(M,A,E);case "JJM-SD26-03"->List.of(N,P);case "JJM-SD26-04"->List.of(M,N,A);case "JJM-SD26-05"->List.of(C,E,M);case "JJM-SD26-06"->List.of(N);
        default->List.of();};}
}
