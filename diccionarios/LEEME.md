# Diccionarios del lector de etiquetas

Cada archivo tiene las palabras que salen en la tabla nutricional de los envases en un idioma. La app los lleva todos dentro.

## Añadir o corregir un idioma

1. Copia `es.txt`, ponle otro nombre (`is.txt`, por ejemplo) y cambia las palabras.
2. Guárdalo como texto UTF-8 y pásalo al móvil.
3. En la app: Ajustes → Idiomas de las etiquetas → Añadir desde un archivo.

Si el archivo se llama como uno de los de la app, lo sustituye. Si funciona bien, mándalo aquí para que lo tenga todo el mundo.

## Cómo se escribe

Una línea por tipo de palabra: la clave en inglés, dos puntos y las palabras separadas por espacios. Da igual poner tildes o mayúsculas. Las líneas que empiezan por `#` son notas.

| Clave | Qué es |
|---|---|
| `name` | Nombre del idioma. Obligatoria |
| `energy` `fat` `saturated` `carbohydrate` `sugar` `protein` `salt` | Lo que siempre lleva la tabla. Obligatorias |
| `fiber` `sodium` | Fibra y sodio (el sodio se convierte en sal) |
| `other` | Otros nutrientes que no se apuntan: monoinsaturadas, almidón, vitaminas… |
| `serving` | Porción, ración, envase |
| `percent` | Siglas del porcentaje diario (VRN, %VD) |
| `ignore` | Palabras que acompañan: «ácidos», «de los cuales», «información» |
| `added` | «añadidos», para no confundir azúcares añadidos con azúcares |
| `traces` | «trazas» |
| `prepared` `negligible` | Principio de «preparado» y de «insignificante» |

Solo alfabeto latino: el lector de letras no reconoce griego, cirílico, árabe ni otros.
