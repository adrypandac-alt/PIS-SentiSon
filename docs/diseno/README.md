# Diseño de SentiSon (claymorfismo)

Propuesta de diseño para personas sordas: cada aviso **se ve** (color, ícono y palabra grande) y **se siente** (ritmo de vibración).

- `pantallas/`: 10 pantallas, hoja de logotipo y sistema visual.
- `logo/`: logotipo en SVG. Principal: `sentison-icono.svg` (mano cuyos dedos son barras de sonido).

Parte de la «Guía UX/UI SentiSon» del equipo (claymorfismo, un color por sonido).

| Ritmo | Significado |
|---|---|
| tres pulsos largos | Peligro |
| corto y largo, dos veces | Importante |
| dos toques cortos | Informativo |

Pendiente de validar con personas sordas. La seña del logotipo alternativo es de la lengua de señas americana, no de la ecuatoriana.
Los ritmos son valores de ejemplo; los reales están en `Vibracion.kt`. Timbre, alarma de humo y nombre aún no están entrenados.
