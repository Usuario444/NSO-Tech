"""Genera datos sinteticos coherentes para NSO-Tech (PostgreSQL + MongoDB) y permite carga directa."""

from __future__ import annotations

import argparse
import csv
import datetime as dt
from dataclasses import dataclass
from decimal import Decimal
import json
import os
from pathlib import Path
import random
import re
import statistics
import sys
import time
from typing import Any
import unicodedata
import urllib.parse

LOCAL_HOSTS = {"127.0.0.1", "localhost", "::1"}
SCHEMA_PG = "ecommerce"
COLECCION_MONGO = "clientes_info"
FECHA_CORTE = dt.date(2026, 12, 6)

NOMBRES = [
    "Lucia", "Mateo", "Sofia", "Santiago", "Camila", "Diego", "Valentina", "Sebastian",
    "Valeria", "Alejandro", "Mariana", "Daniel", "Andrea", "Joaquin", "Paula", "Gabriel",
    "Fernanda", "Nicolas", "Antonella", "Martin", "Ximena", "Rodrigo", "Carolina", "Emilio",
    "Natalia", "Alonso", "Daniela", "Adriana", "Bruno", "Renata", "Gonzalo", "Claudia",
]

APELLIDOS = [
    "Alvarez", "Flores", "Soto", "Paredes", "Quispe", "Rojas", "Mendoza", "Castillo",
    "Vargas", "Salazar", "Torres", "Guzman", "Herrera", "Chavez", "Navarro", "Morales",
    "Delgado", "Ramos", "Ortega", "Vega", "Fuentes", "Silva", "Cruz", "Leon",
    "Palomino", "Huaman", "Espinoza", "Cabrera", "Campos", "Pena", "Aguilar", "Miranda",
]

CATEGORIAS_PRODUCTO = [
    ("Mochila", ["urbana", "ejecutiva", "compacta", "impermeable", "deportiva", "modular"]),
    ("Botella termica", ["acero", "mate", "deportiva", "clasica", "doble pared"]),
    ("Cuaderno", ["tapa dura", "punteado", "cuadriculado", "reciclado", "ejecutivo"]),
    ("Organizador", ["de escritorio", "modular", "de cables", "vertical", "plegable"]),
    ("Lampara LED", ["articulada", "recargable", "minimalista", "con pinza", "calida"]),
    ("Teclado", ["mecanico", "compacto", "inalambrico", "silencioso", "ergonomico"]),
    ("Mouse", ["ergonomico", "inalambrico", "optico", "recargable", "silencioso"]),
    ("Soporte", ["para laptop", "plegable", "de aluminio", "para monitor", "magnetico"]),
    ("Audifonos", ["diadema", "inalambricos", "con microfono", "de estudio", "plegables"]),
    ("Funda", ["acolchada", "neopreno", "rigida", "termosellada", "impermeable"]),
    ("Cargador", ["rapido USB-C", "doble puerto", "compacto", "multivoltaje", "magnetico"]),
    ("Hub USB-C", ["4 puertos", "HDMI 4K", "aluminio", "con lector SD", "ethernet"]),
    ("Libreta", ["de bolsillo", "cosida", "con elastico", "archivador", "tecnica"]),
    ("Estuche", ["rigido", "de viaje", "portalapices", "multiuso", "impermeable"]),
    ("Base", ["refrigerante", "antideslizante", "giratoria", "elevadora", "compacta"]),
    ("Cable", ["trenzado USB-C", "HDMI 2m", "carga rapida", "de audio", "en espiral"]),
    ("Boligrafo", ["tinta gel", "metalico", "ergonomico", "retráctil", "fino"]),
    ("Agenda", ["semanal", "anual", "ejecutiva", "minimalista", "de escritorio"]),
    ("Maletin", ["ejecutivo", "bandolera", "acolchado", "expandible", "ligero"]),
    ("Termo", ["viajero", "clasico", "con filtro", "inoxidable", "mate"]),
]

COMENTARIOS_PRECOMPRA = [
    "Me gustaria recibir alertas cuando haya reposicion de stock.",
    "Sugiero ampliar colores disponibles en articulos de oficina.",
    "Quisiera consultar los tiempos de envio antes de comprar.",
    "Prefiero recibir novedades del catalogo por correo.",
]

COMENTARIOS_COMPRA = [
    "El pedido llego dentro del plazo estimado y en buen estado.",
    "Solicito comprobante electronico con RUC para futuras compras.",
    "Excelente embalaje, el producto coincide con la descripcion.",
    "Prefiero coordinar la entrega en horario de tarde.",
    "Hubo una demora menor en el despacho, pero atencion resolvio rapido.",
    "Buena relacion entre precio y calidad de materiales.",
    "Confirmo recepcion conforme; el seguimiento por correo funciono bien.",
]

COMENTARIOS_RECURRENTE = [
    "Compra recurrente sin inconvenientes en la pasarela de pago.",
]

COMENTARIOS_MUESTRA = COMENTARIOS_PRECOMPRA + COMENTARIOS_COMPRA + COMENTARIOS_RECURRENTE

IDIOMAS = ["ES", "ES", "ES", "ES", "EN"]
METODOS_PAGO = ["Tarjeta", "Transferencia", "Yape", "Plin", "Tarjeta"]


@dataclass(frozen=True)
class DatasetSintetico:
    productos: list[dict[str, Any]]
    clientes: list[dict[str, Any]]
    pedidos: list[dict[str, Any]]
    detalles: list[dict[str, Any]]
    perfiles_mongo: list[dict[str, Any]]

    def resumen(self) -> dict[str, int]:
        total = (
            len(self.productos)
            + len(self.clientes)
            + len(self.pedidos)
            + len(self.detalles)
            + len(self.perfiles_mongo)
        )
        return {
            "productos": len(self.productos),
            "clientes": len(self.clientes),
            "pedidos": len(self.pedidos),
            "detalle_pedido": len(self.detalles),
            "clientes_info": len(self.perfiles_mongo),
            "total": total,
        }


def normalizar_ascii(texto: str) -> str:
    crudo = unicodedata.normalize("NFKD", texto).encode("ascii", "ignore").decode("ascii")
    return re.sub(r"[^a-z0-9]+", ".", crudo.lower()).strip(".")


def generar_productos(cantidad: int, rng: random.Random, id_inicio: int) -> list[dict[str, Any]]:
    productos: list[dict[str, Any]] = []
    combinaciones = [
        f"{base} {variante}"
        for base, variantes in CATEGORIAS_PRODUCTO
        for variante in variantes
    ]
    rng.shuffle(combinaciones)
    colores = ["Negro", "Azul", "Gris", "Arena", "Verde", "Grafito"]
    for idx in range(cantidad):
        if idx < len(combinaciones):
            nombre = combinaciones[idx]
        else:
            base_nombre = combinaciones[idx % len(combinaciones)]
            nombre = f"{base_nombre} {colores[idx % len(colores)]} #{idx + 1}"
        nombre = nombre[:100]
        precio_centavos = rng.randrange(1200, 35000, 10)
        precio = (Decimal(precio_centavos) / Decimal(100)).quantize(Decimal("0.01"))
        productos.append({
            "id_producto": id_inicio + idx,
            "nombre": nombre,
            "precio": precio,
        })
    return productos


def generar_clientes(
    cantidad: int,
    rng: random.Random,
    id_inicio: int,
    etiqueta_lote: str,
) -> list[dict[str, Any]]:
    clientes: list[dict[str, Any]] = []
    inicio_fecha = dt.date(2025, 1, 5)
    rango_dias = (dt.date(2026, 11, 25) - inicio_fecha).days
    sufijo = f".{etiqueta_lote}" if etiqueta_lote else ""

    for idx in range(cantidad):
        id_cliente = id_inicio + idx
        n1 = NOMBRES[rng.randrange(len(NOMBRES))]
        a1 = APELLIDOS[rng.randrange(len(APELLIDOS))]
        a2 = APELLIDOS[rng.randrange(len(APELLIDOS))]
        nombre = f"{n1} {a1} {a2}"[:150]
        correo_local = f"{normalizar_ascii(n1)}.{normalizar_ascii(a1)}.{id_cliente}{sufijo}"
        email = f"{correo_local[:128]}@nso-demo.pe"
        telefono = f"9{rng.randint(10000000, 99999999)}" if rng.random() >= 0.15 else None
        fecha_registro = inicio_fecha + dt.timedelta(days=rng.randint(0, rango_dias))
        clientes.append({
            "id_cliente": id_cliente,
            "nombre": nombre,
            "email": email,
            "telefono": telefono,
            "fecha_registro": fecha_registro,
        })
    return clientes


def asignar_cantidades_pedidos(
    clientes: list[dict[str, Any]],
    cantidad_pedidos: int,
    rng: random.Random,
) -> list[int]:
    cantidad_clientes = len(clientes)
    if cantidad_clientes <= 0 or cantidad_pedidos <= 0:
        return [0] * cantidad_clientes

    # Mezcla realista: ~10% sin pedidos (evitando multiplos de 10 para no vaciar IDs redondos como 100 o 300).
    pesos: list[float] = []
    frecuentes = max(1, min(20, cantidad_clientes // 250)) if cantidad_pedidos >= cantidad_clientes else 0
    sin_pedidos_prob = 0.10 if cantidad_pedidos <= cantidad_clientes * 3 else 0.0

    for idx, cliente in enumerate(clientes):
        id_cli = cliente["id_cliente"]
        if idx < frecuentes:
            pesos.append(16.0)
        elif id_cli % 10 != 0 and rng.random() < sin_pedidos_prob:
            pesos.append(0.0)
        else:
            pesos.append(0.5 + rng.random() * 2.5)

    if sum(pesos) <= 0:
        pesos = [1.0] * cantidad_clientes

    asignados = [0] * cantidad_clientes
    restantes = cantidad_pedidos

    # Garantiza al menos 1 compra en IDs redondos (multiplos de 100 y 10) cuando el volumen lo permite.
    prioridad_100 = [i for i, c in enumerate(clientes) if c["id_cliente"] % 100 == 0 and pesos[i] > 0]
    prioridad_10 = [
        i for i, c in enumerate(clientes) if c["id_cliente"] % 10 == 0 and c["id_cliente"] % 100 != 0 and pesos[i] > 0
    ]
    for idx in prioridad_100 + prioridad_10:
        if restantes <= 0:
            break
        asignados[idx] += 1
        restantes -= 1

    clientes_validos = [i for i, p in enumerate(pesos) if p > 0]
    for _ in range(restantes):
        elegido = rng.choices(clientes_validos, weights=[pesos[i] for i in clientes_validos], k=1)[0]
        asignados[elegido] += 1
    return asignados


def generar_pedidos_y_detalles(
    clientes: list[dict[str, Any]],
    productos: list[dict[str, Any]],
    cantidad_pedidos: int,
    cantidad_detalles: int,
    rng: random.Random,
    id_pedido_inicio: int,
    id_detalle_inicio: int,
) -> tuple[list[dict[str, Any]], list[dict[str, Any]]]:
    if cantidad_pedidos > 0 and cantidad_detalles < cantidad_pedidos:
        raise ValueError("La cantidad de detalles debe ser al menos igual a la cantidad de pedidos.")
    if cantidad_pedidos > 0 and not productos:
        raise ValueError("Se requiere al menos un producto para generar pedidos.")

    conteos = asignar_cantidades_pedidos(clientes, cantidad_pedidos, rng)
    pares_cliente_fecha: list[tuple[int, dt.date]] = []
    for cliente, n_pedidos in zip(clientes, conteos):
        inicio = cliente["fecha_registro"]
        ventana = max(0, (FECHA_CORTE - inicio).days)
        for _ in range(n_pedidos):
            fecha_pedido = inicio + dt.timedelta(days=rng.randint(0, ventana))
            pares_cliente_fecha.append((cliente["id_cliente"], fecha_pedido))

    # Distribuye detalles extra en dos pasadas para respetar limite por pedido y alcanzar cantidad_detalles.
    lineas_por_pedido = [1] * cantidad_pedidos
    extras = cantidad_detalles - cantidad_pedidos
    max_lineas = min(len(productos), 6)
    indices = list(range(cantidad_pedidos))
    rng.shuffle(indices)
    for pos in indices:
        if extras == 0:
            break
        if lineas_por_pedido[pos] < max_lineas and rng.random() < 0.45:
            sumar = min(extras, max_lineas - lineas_por_pedido[pos], rng.randint(1, 2))
            lineas_por_pedido[pos] += sumar
            extras -= sumar
    for pos in indices:
        if extras == 0:
            break
        disponible = max_lineas - lineas_por_pedido[pos]
        if disponible > 0:
            sumar = min(extras, disponible)
            lineas_por_pedido[pos] += sumar
            extras -= sumar

    if extras > 0:
        raise ValueError(
            "No hay suficientes productos o capacidad por pedido para alcanzar los detalles pedidos."
        )

    pedidos: list[dict[str, Any]] = []
    detalles: list[dict[str, Any]] = []
    detalle_id = id_detalle_inicio

    for offset, ((id_cliente, fecha_pedido), n_lineas) in enumerate(
        zip(pares_cliente_fecha, lineas_por_pedido)
    ):
        id_pedido = id_pedido_inicio + offset
        elegidos = rng.sample(productos, k=n_lineas)
        total = Decimal("0.00")
        for prod in elegidos:
            cantidad = rng.randint(1, 4)
            precio_unit: Decimal = prod["precio"]
            subtotal = (precio_unit * Decimal(cantidad)).quantize(Decimal("0.01"))
            total += subtotal
            detalles.append({
                "id_detalle": detalle_id,
                "id_pedido": id_pedido,
                "id_producto": prod["id_producto"],
                "cantidad": cantidad,
                "precio_unitario": precio_unit,
                "subtotal": subtotal,
            })
            detalle_id += 1
        pedidos.append({
            "id_pedido": id_pedido,
            "id_cliente": id_cliente,
            "fecha_pedido": fecha_pedido,
            "total": total.quantize(Decimal("0.01")),
        })

    return pedidos, detalles


def marca_temporal_en_ventana(
    fecha_inicio: dt.date,
    fecha_fin: dt.date,
    rng: random.Random,
) -> dt.datetime:
    inicio_ts = dt.datetime.combine(fecha_inicio, dt.time(9, 0), tzinfo=dt.timezone.utc)
    fin_ts = dt.datetime.combine(fecha_fin, dt.time(22, 0), tzinfo=dt.timezone.utc)
    rango_seg = max(3600, int((fin_ts - inicio_ts).total_seconds()))
    return inicio_ts + dt.timedelta(seconds=rng.randint(0, rango_seg))


def generar_perfiles_mongo(
    clientes: list[dict[str, Any]],
    pedidos: list[dict[str, Any]],
    cantidad_perfiles: int,
    rng: random.Random,
) -> list[dict[str, Any]]:
    if cantidad_perfiles <= 0:
        return []
    if cantidad_perfiles > len(clientes):
        raise ValueError("Los perfiles MongoDB no pueden superar la cantidad de clientes.")

    pedidos_por_cliente: dict[int, list[dt.date]] = {}
    for pedido in pedidos:
        pedidos_por_cliente.setdefault(pedido["id_cliente"], []).append(pedido["fecha_pedido"])
    for fechas_cli in pedidos_por_cliente.values():
        fechas_cli.sort()

    # Incluye los primeros clientes y multiplos de 100 (ej. 100, 300) y muestrea el resto hasta ~80%.
    anclas = [c for idx, c in enumerate(clientes) if idx < 30 or c["id_cliente"] % 100 == 0]
    ids_ancla = {c["id_cliente"] for c in anclas[:cantidad_perfiles]}
    seleccionados = anclas[:cantidad_perfiles]
    restantes = [c for c in clientes if c["id_cliente"] not in ids_ancla]
    faltan = cantidad_perfiles - len(seleccionados)
    if faltan > 0:
        seleccionados.extend(rng.sample(restantes, k=faltan))

    perfiles: list[dict[str, Any]] = []
    for cliente in seleccionados:
        fechas_ped = pedidos_por_cliente.get(cliente["id_cliente"], [])
        comentarios: list[dict[str, Any]] = []

        if not fechas_ped:
            # Clientes sin pedidos solo pueden tener preferencias o consultas previas de catalogo/stock.
            if rng.random() < 0.35:
                comentarios.append({
                    "texto": rng.choice(COMENTARIOS_PRECOMPRA),
                    "fecha": marca_temporal_en_ventana(cliente["fecha_registro"], FECHA_CORTE, rng),
                })
        else:
            if cliente["id_cliente"] <= 10 or cliente["id_cliente"] % 100 == 0:
                n_comentarios = rng.choices([1, 2, 3], weights=[50, 35, 15], k=1)[0]
            else:
                n_comentarios = rng.choices([0, 1, 2, 3, 4], weights=[22, 38, 24, 11, 5], k=1)[0]
            catalogo_post = list(COMENTARIOS_COMPRA)
            if len(fechas_ped) >= 2:
                catalogo_post.extend(COMENTARIOS_RECURRENTE)
            for _ in range(n_comentarios):
                if rng.random() < 0.2:
                    texto = rng.choice(COMENTARIOS_PRECOMPRA)
                    fecha_utc = marca_temporal_en_ventana(cliente["fecha_registro"], FECHA_CORTE, rng)
                else:
                    texto = rng.choice(catalogo_post)
                    if texto in COMENTARIOS_RECURRENTE:
                        fecha_ref = rng.choice(fechas_ped[1:])
                    else:
                        fecha_ref = rng.choice(fechas_ped)
                    tope = min(FECHA_CORTE, fecha_ref + dt.timedelta(days=14))
                    fecha_utc = marca_temporal_en_ventana(fecha_ref, tope, rng)
                comentarios.append({"texto": texto, "fecha": fecha_utc})
            comentarios.sort(key=lambda item: item["fecha"])

        perfiles.append({
            "id_cliente": cliente["id_cliente"],
            "comentarios": comentarios,
            "preferencias": {
                "idioma": rng.choice(IDIOMAS),
                "metodo_pago": rng.choice(METODOS_PAGO),
                "notificaciones": rng.random() < 0.72,
            },
        })
    return perfiles


def generar_dataset(
    *,
    productos: int,
    clientes: int,
    pedidos: int,
    detalles: int,
    perfiles_mongo: int,
    seed: int,
    id_producto_inicio: int = 1,
    id_cliente_inicio: int = 1,
    id_pedido_inicio: int = 1,
    id_detalle_inicio: int = 1,
    etiqueta_lote: str = "",
) -> DatasetSintetico:
    rng = random.Random(seed)
    prods = generar_productos(productos, rng, id_producto_inicio)
    clis = generar_clientes(clientes, rng, id_cliente_inicio, etiqueta_lote)
    peds, dets = generar_pedidos_y_detalles(
        clis, prods, pedidos, detalles, rng, id_pedido_inicio, id_detalle_inicio
    )
    perfiles = generar_perfiles_mongo(clis, peds, perfiles_mongo, rng)
    return DatasetSintetico(prods, clis, peds, dets, perfiles)


def a_extended_json(perfiles: list[dict[str, Any]]) -> list[dict[str, Any]]:
    """Convierte perfiles al formato MongoDB Extended JSON v2 esperado por Compass y mongoimport."""
    salida: list[dict[str, Any]] = []
    for perfil in perfiles:
        salida.append({
            "id_cliente": {"$numberInt": str(perfil["id_cliente"])},
            "comentarios": [
                {
                    "texto": item["texto"],
                    "fecha": {"$date": item["fecha"].strftime("%Y-%m-%dT%H:%M:%SZ")},
                }
                for item in perfil["comentarios"]
            ],
            "preferencias": {
                "idioma": perfil["preferencias"]["idioma"],
                "metodo_pago": perfil["preferencias"]["metodo_pago"],
                "notificaciones": bool(perfil["preferencias"]["notificaciones"]),
            },
        })
    return salida


def literal_sql(valor: Any) -> str:
    if valor is None:
        return "NULL"
    if isinstance(valor, Decimal):
        return format(valor, "f")
    if isinstance(valor, dt.date):
        return f"'{valor.isoformat()}'"
    if isinstance(valor, int):
        return str(valor)
    texto = str(valor).replace("'", "''")
    return f"'{texto}'"


def escribir_csv(ruta: Path, columnas: list[str], filas: list[dict[str, Any]]) -> None:
    with ruta.open("w", encoding="utf-8", newline="") as handle:
        writer = csv.writer(handle)
        writer.writerow(columnas)
        for fila in filas:
            valores = []
            for col in columnas:
                val = fila[col]
                if val is None:
                    valores.append("")
                elif isinstance(val, Decimal):
                    valores.append(format(val, "f"))
                elif isinstance(val, dt.date):
                    valores.append(val.isoformat())
                else:
                    valores.append(str(val))
            writer.writerow(valores)


def escribir_sql_lotes(ruta: Path, dataset: DatasetSintetico, tam_lote: int = 1000) -> None:
    especificaciones = [
        ("productos", ["id_producto", "nombre", "precio"], dataset.productos),
        ("clientes", ["id_cliente", "nombre", "email", "telefono", "fecha_registro"], dataset.clientes),
        ("pedidos", ["id_pedido", "id_cliente", "fecha_pedido", "total"], dataset.pedidos),
        (
            "detalle_pedido",
            ["id_detalle", "id_pedido", "id_producto", "cantidad", "precio_unitario", "subtotal"],
            dataset.detalles,
        ),
    ]
    secuencias = [
        ("productos", "id_producto"),
        ("clientes", "id_cliente"),
        ("pedidos", "id_pedido"),
        ("detalle_pedido", "id_detalle"),
    ]
    with ruta.open("w", encoding="utf-8", newline="\n") as handle:
        handle.write("BEGIN;\n")
        handle.write(f"SET LOCAL search_path TO {SCHEMA_PG};\n\n")
        for tabla, columnas, filas in especificaciones:
            cols_sql = ", ".join(columnas)
            for idx in range(0, len(filas), tam_lote):
                bloque = filas[idx : idx + tam_lote]
                tuplas = ",\n    ".join(
                    "(" + ", ".join(literal_sql(item[c]) for c in columnas) + ")"
                    for item in bloque
                )
                handle.write(f"INSERT INTO {SCHEMA_PG}.{tabla} ({cols_sql}) VALUES\n    {tuplas};\n\n")
        for tabla, col_id in secuencias:
            handle.write(
                f"SELECT setval(pg_get_serial_sequence('{SCHEMA_PG}.{tabla}', '{col_id}'), "
                f"GREATEST(COALESCE((SELECT MAX({col_id}) FROM {SCHEMA_PG}.{tabla}), 1), 1), "
                f"(SELECT EXISTS (SELECT 1 FROM {SCHEMA_PG}.{tabla})));\n"
            )
        handle.write("\nCOMMIT;\n")


def exportar_archivos(dataset: DatasetSintetico, carpeta: Path) -> list[Path]:
    carpeta.mkdir(parents=True, exist_ok=True)
    rutas = [
        carpeta / "01_productos.csv",
        carpeta / "02_clientes.csv",
        carpeta / "03_pedidos.csv",
        carpeta / "04_detalle_pedido.csv",
        carpeta / "00_cargar_postgresql.sql",
        carpeta / "05_clientes_info.json",
    ]
    escribir_csv(rutas[0], ["id_producto", "nombre", "precio"], dataset.productos)
    escribir_csv(rutas[1], ["id_cliente", "nombre", "email", "telefono", "fecha_registro"], dataset.clientes)
    escribir_csv(rutas[2], ["id_pedido", "id_cliente", "fecha_pedido", "total"], dataset.pedidos)
    escribir_csv(
        rutas[3],
        ["id_detalle", "id_pedido", "id_producto", "cantidad", "precio_unitario", "subtotal"],
        dataset.detalles,
    )
    escribir_sql_lotes(rutas[4], dataset)
    with rutas[5].open("w", encoding="utf-8", newline="\n") as handle:
        json.dump(a_extended_json(dataset.perfiles_mongo), handle, ensure_ascii=False, indent=2)
    return rutas


def cargar_archivo_entorno(ruta: Path) -> dict[str, str]:
    if not ruta.is_file():
        raise FileNotFoundError(f"No existe el archivo de entorno: {ruta}")
    valores: dict[str, str] = {}
    for linea in ruta.read_text(encoding="utf-8-sig").splitlines():
        if not linea.strip() or linea.lstrip().startswith("#"):
            continue
        match = re.match(r"^([A-Z][A-Z0-9_]*?)=(.*)$", linea)
        if not match:
            raise ValueError(f"Linea invalida en archivo de entorno {ruta.name}.")
        valores[match.group(1)] = match.group(2)
    return valores


def normalizar_pg_url(pg_url: str) -> str:
    limpia = pg_url[len("jdbc:") :] if pg_url.startswith("jdbc:") else pg_url
    partes = urllib.parse.urlsplit(limpia)
    if not partes.query:
        return limpia
    jdbc_solo = {"currentSchema", "connectTimeout", "socketTimeout"}
    pares = urllib.parse.parse_qsl(partes.query, keep_blank_values=True)
    pares_norm = [
        (k, v.replace("\\", "/") if k == "sslrootcert" else v)
        for k, v in pares
        if k not in jdbc_solo
    ]
    nueva_query = urllib.parse.urlencode(pares_norm, safe="/:\\", quote_via=urllib.parse.quote)
    return urllib.parse.urlunsplit((partes.scheme, partes.netloc, partes.path, nueva_query, partes.fragment))


def obtener_config_conexion(
    env: dict[str, str],
    requiere_escritura: bool = True,
) -> tuple[str, str, str, str, str]:
    pg_url = env.get("PG_ADMIN_URL") or env.get("PG_URL") or ""
    pg_user = env.get("PG_ADMIN_USER") or env.get("PG_USER") or ""
    pg_password = env.get("PG_ADMIN_PASSWORD") or env.get("PG_PASSWORD") or ""
    mongo_uri = env.get("MONGODB_ADMIN_URI") or env.get("MONGODB_URI") or ""
    if not pg_url or not pg_user or not mongo_uri:
        raise ValueError(
            "Faltan variables requeridas (PG_ADMIN_URL/PG_URL, PG_ADMIN_USER/PG_USER y MONGODB_URI/MONGODB_ADMIN_URI)."
        )
    if requiere_escritura and (pg_user == "ecommerce_app" or pg_user.startswith("ecommerce_app.")):
        raise PermissionError(
            "El usuario ecommerce_app solo tiene permisos de lectura en clientes y pedidos. "
            "Usa .env.local o .env.cloud con PG_ADMIN_*."
        )
    pg_url = normalizar_pg_url(pg_url)
    mongo_db = urllib.parse.urlparse(mongo_uri).path.lstrip("/").split("?")[0] or "ecommerce_db"
    return pg_url, pg_user, pg_password, mongo_uri, mongo_db


def es_host_local(uri: str) -> bool:
    sin_prefijo = uri[5:] if uri.startswith("jdbc:") else uri
    parsed = urllib.parse.urlparse(sin_prefijo)
    host = (parsed.hostname or "").lower()
    if host in LOCAL_HOSTS:
        return True
    # En SRV de Atlas hay multiples hosts y esquema mongodb+srv siempre es remoto.
    if parsed.scheme == "mongodb+srv":
        return False
    return False


def validar_destino_seguro(
    pg_url: str,
    mongo_uri: str,
    confirmar_nube: bool,
    modo: str,
    confirmar_limpieza: bool,
) -> bool:
    remoto = not (es_host_local(pg_url) and es_host_local(mongo_uri))
    if remoto and not confirmar_nube:
        raise PermissionError(
            "El entorno apunta a un servidor remoto (Supabase/Atlas). Agrega --confirmar-nube para autorizar la carga."
        )
    if remoto and modo == "limpiar" and not confirmar_limpieza:
        raise PermissionError(
            "Truncar/limpiar datos en Supabase/Atlas requiere --confirmar-limpieza ademas de --confirmar-nube."
        )
    return remoto


def enmascarar_destino(uri: str) -> str:
    parsed = urllib.parse.urlparse(uri)
    host = parsed.hostname or "<desconocido>"
    port = f":{parsed.port}" if parsed.port else ""
    db = parsed.path or ""
    return f"{parsed.scheme}://{host}{port}{db}"


def importar_drivers() -> tuple[Any, Any]:
    try:
        import psycopg  # type: ignore
        import psycopg.errors  # type: ignore
        import pymongo  # type: ignore
        import pymongo.errors  # type: ignore
    except ImportError as error:
        raise RuntimeError(
            "Faltan psycopg o pymongo. Instala scripts/requirements-datos.txt antes de usar --cargar o --medir."
        ) from error
    return psycopg, pymongo


def insertar_lotes_pg(
    cur: Any,
    tabla: str,
    columnas: list[str],
    filas: list[dict[str, Any]],
    tam_lote: int,
) -> None:
    if not filas:
        return
    cols_sql = ", ".join(columnas)
    marcador_fila = "(" + ", ".join(["%s"] * len(columnas)) + ")"
    for idx in range(0, len(filas), tam_lote):
        bloque = filas[idx : idx + tam_lote]
        placeholders = ", ".join([marcador_fila] * len(bloque))
        sql = f"INSERT INTO {SCHEMA_PG}.{tabla} ({cols_sql}) VALUES {placeholders}"
        params = [fila[col] for fila in bloque for col in columnas]
        cur.execute(sql, params)
    print(f"  - PostgreSQL {SCHEMA_PG}.{tabla}: {len(filas)} filas cargadas", flush=True)


def copiar_doc_mongo(doc: dict[str, Any]) -> dict[str, Any]:
    return {
        "id_cliente": doc["id_cliente"],
        "comentarios": [dict(c) for c in doc["comentarios"]],
        "preferencias": dict(doc["preferencias"]),
    }


def cargar_mongo_perfiles(
    coleccion: Any,
    perfiles: list[dict[str, Any]],
    tam_lote: int,
    reemplazar_en_sitio: bool,
    pymongo: Any,
) -> None:
    if not reemplazar_en_sitio:
        for idx in range(0, len(perfiles), tam_lote):
            lote_mongo = [copiar_doc_mongo(doc) for doc in perfiles[idx : idx + tam_lote]]
            coleccion.insert_many(lote_mongo, ordered=False)
        return

    ids_existentes = [doc["_id"] for doc in coleccion.find({}, {"_id": 1})]
    if len(ids_existentes) > len(perfiles):
        raise RuntimeError(
            f"Hay {len(ids_existentes)} documentos en MongoDB y solo {len(perfiles)} nuevos; "
            "sin permiso 'remove' no se pueden eliminar los sobrantes."
        )
    max_doc = coleccion.find_one(sort=[("id_cliente", -1)], projection={"id_cliente": 1})
    max_exist = int(max_doc["id_cliente"]) if max_doc else 0
    max_nuevo = max((doc["id_cliente"] for doc in perfiles), default=0)
    base_temporal = max(1_000_000_000, max_exist + 1_000_000, max_nuevo + 1_000_000)

    for idx in range(0, len(ids_existentes), tam_lote):
        lote_oids = ids_existentes[idx : idx + tam_lote]
        ops = [
            pymongo.UpdateOne({"_id": oid}, {"$set": {"id_cliente": base_temporal + idx + pos}})
            for pos, oid in enumerate(lote_oids)
        ]
        coleccion.bulk_write(ops, ordered=False)

    reemplazados = len(ids_existentes)
    for idx in range(0, reemplazados, tam_lote):
        ops = [
            pymongo.ReplaceOne({"_id": oid}, copiar_doc_mongo(doc))
            for oid, doc in zip(ids_existentes[idx : idx + tam_lote], perfiles[idx : idx + tam_lote])
        ]
        coleccion.bulk_write(ops, ordered=False)

    for idx in range(reemplazados, len(perfiles), tam_lote):
        lote_mongo = [copiar_doc_mongo(doc) for doc in perfiles[idx : idx + tam_lote]]
        coleccion.insert_many(lote_mongo, ordered=False)


def ejecutar_carga_directa(
    args: argparse.Namespace,
    env: dict[str, str],
) -> DatasetSintetico:
    if args.lote < 1 or args.lote > 5000:
        raise ValueError("El tamano de --lote debe estar entre 1 y 5000.")
    if args.id_inicio < 1:
        raise ValueError("--id-inicio debe ser al menos 1.")
    pg_url, pg_user, pg_password, mongo_uri, mongo_db = obtener_config_conexion(env, requiere_escritura=True)
    remoto = validar_destino_seguro(
        pg_url, mongo_uri, args.confirmar_nube, args.modo, args.confirmar_limpieza
    )
    psycopg, pymongo = importar_drivers()

    print(f"Destino PostgreSQL: {enmascarar_destino(pg_url)} ({'NUBE' if remoto else 'LOCAL'})")
    print(f"Destino MongoDB:    {enmascarar_destino(mongo_uri)} ({'NUBE' if remoto else 'LOCAL'})")

    t_inicio = time.perf_counter()
    with psycopg.connect(pg_url, user=pg_user, password=pg_password, prepare_threshold=None) as pg_conn:
        with pymongo.MongoClient(mongo_uri, serverSelectionTimeoutMS=8000) as mongo_client:
            db_mongo = mongo_client[mongo_db]
            coleccion = db_mongo[COLECCION_MONGO]
            db_mongo.command("ping")

            with pg_conn.cursor() as cur:
                cur.execute(f"SET search_path TO {SCHEMA_PG}")
                try:
                    cur.execute(
                        f"""
                        SELECT
                            (SELECT COUNT(*) FROM {SCHEMA_PG}.productos),
                            (SELECT COUNT(*) FROM {SCHEMA_PG}.clientes),
                            (SELECT COUNT(*) FROM {SCHEMA_PG}.pedidos),
                            (SELECT COUNT(*) FROM {SCHEMA_PG}.detalle_pedido)
                        """
                    )
                except psycopg.errors.UndefinedTable as error:
                    raise RuntimeError(
                        f"Falta crear el esquema '{SCHEMA_PG}' y sus tablas "
                        "(productos, clientes, pedidos, detalle_pedido) en PostgreSQL antes de cargar."
                    ) from error
                c_prod, c_cli, c_ped, c_det = cur.fetchone()
                pg_existentes = c_prod + c_cli + c_ped + c_det
                mongo_existentes = coleccion.count_documents({})

                if (pg_existentes > 0 or mongo_existentes > 0) and args.modo == "estricto":
                    raise RuntimeError(
                        f"Las bases no estan vacias (PG={pg_existentes}, Mongo={mongo_existentes}). "
                        "Usa --modo append para agregar o --modo limpiar para reiniciar."
                    )

                id_prod_ini = args.id_inicio
                id_cli_ini = args.id_inicio
                id_ped_ini = args.id_inicio
                id_det_ini = args.id_inicio
                etiqueta_lote = ""

                reemplazar_mongo_en_sitio = False
                if args.modo == "limpiar":
                    cur.execute(
                        f"TRUNCATE {SCHEMA_PG}.detalle_pedido, {SCHEMA_PG}.pedidos, "
                        f"{SCHEMA_PG}.productos, {SCHEMA_PG}.clientes RESTART IDENTITY"
                    )
                    if mongo_existentes > 0:
                        try:
                            coleccion.delete_many({})
                        except pymongo.errors.OperationFailure:
                            if mongo_existentes > args.perfiles_mongo:
                                raise RuntimeError(
                                    f"MongoDB no permite 'remove' para borrar {mongo_existentes} documentos "
                                    f"(y la carga nueva solo tiene {args.perfiles_mongo}). Vacia {COLECCION_MONGO} manualmente."
                                )
                            reemplazar_mongo_en_sitio = True
                            print(
                                "  - Aviso MongoDB: sin permiso 'remove'; se actualizaran documentos en sitio "
                                "en dos pasadas sin crear duplicados.",
                                flush=True,
                            )
                elif args.modo == "append" and (pg_existentes > 0 or mongo_existentes > 0):
                    cur.execute(
                        f"""
                        SELECT
                            COALESCE((SELECT MAX(id_producto) FROM {SCHEMA_PG}.productos), 0),
                            COALESCE((SELECT MAX(id_cliente) FROM {SCHEMA_PG}.clientes), 0),
                            COALESCE((SELECT MAX(id_pedido) FROM {SCHEMA_PG}.pedidos), 0),
                            COALESCE((SELECT MAX(id_detalle) FROM {SCHEMA_PG}.detalle_pedido), 0)
                        """
                    )
                    max_prod, max_cli, max_ped, max_det = cur.fetchone()
                    max_mongo_doc = coleccion.find_one(sort=[("id_cliente", -1)], projection={"id_cliente": 1})
                    max_mongo_cli = int(max_mongo_doc["id_cliente"]) if max_mongo_doc else 0
                    id_prod_ini = max(max_prod + 1, args.id_inicio)
                    id_cli_ini = max(max_cli + 1, max_mongo_cli + 1, args.id_inicio)
                    id_ped_ini = max(max_ped + 1, args.id_inicio)
                    id_det_ini = max(max_det + 1, args.id_inicio)
                    etiqueta_lote = f"b{id_cli_ini}"

                dataset = generar_dataset(
                    productos=args.productos,
                    clientes=args.clientes,
                    pedidos=args.pedidos,
                    detalles=args.detalles,
                    perfiles_mongo=args.perfiles_mongo,
                    seed=args.seed + max(0, id_cli_ini - args.id_inicio),
                    id_producto_inicio=id_prod_ini,
                    id_cliente_inicio=id_cli_ini,
                    id_pedido_inicio=id_ped_ini,
                    id_detalle_inicio=id_det_ini,
                    etiqueta_lote=etiqueta_lote,
                )

                cur.execute(f"SET LOCAL search_path TO {SCHEMA_PG}")
                insertar_lotes_pg(cur, "productos", ["id_producto", "nombre", "precio"], dataset.productos, args.lote)
                insertar_lotes_pg(
                    cur,
                    "clientes",
                    ["id_cliente", "nombre", "email", "telefono", "fecha_registro"],
                    dataset.clientes,
                    args.lote,
                )
                insertar_lotes_pg(
                    cur,
                    "pedidos",
                    ["id_pedido", "id_cliente", "fecha_pedido", "total"],
                    dataset.pedidos,
                    args.lote,
                )
                insertar_lotes_pg(
                    cur,
                    "detalle_pedido",
                    ["id_detalle", "id_pedido", "id_producto", "cantidad", "precio_unitario", "subtotal"],
                    dataset.detalles,
                    args.lote,
                )

                for tabla, col_id in [
                    ("productos", "id_producto"),
                    ("clientes", "id_cliente"),
                    ("pedidos", "id_pedido"),
                    ("detalle_pedido", "id_detalle"),
                ]:
                    cur.execute(
                        f"SELECT setval(pg_get_serial_sequence('{SCHEMA_PG}.{tabla}', '{col_id}'), "
                        f"GREATEST(COALESCE((SELECT MAX({col_id}) FROM {SCHEMA_PG}.{tabla}), 1), 1), "
                        f"(SELECT EXISTS (SELECT 1 FROM {SCHEMA_PG}.{tabla})))"
                    )
            pg_conn.commit()

            try:
                indices_mongo = coleccion.index_information()
                tiene_indice_cliente = any(
                    spec.get("key") == [("id_cliente", 1)] for spec in indices_mongo.values()
                )
                if not tiene_indice_cliente:
                    coleccion.create_index([("id_cliente", 1)], unique=True)
            except pymongo.errors.OperationFailure:
                print(
                    "  - Aviso MongoDB: el usuario actual no puede listar/crear indices; "
                    "se continua asumiendo indice unico {id_cliente: 1} ya creado.",
                    flush=True,
                )

            cargar_mongo_perfiles(
                coleccion,
                dataset.perfiles_mongo,
                args.lote,
                reemplazar_mongo_en_sitio,
                pymongo,
            )
            print(f"  - MongoDB {mongo_db}.{COLECCION_MONGO}: {len(dataset.perfiles_mongo)} documentos cargados", flush=True)

    segundos = time.perf_counter() - t_inicio
    print(f"Carga directa completada en {segundos:.2f} s: {dataset.resumen()}")
    return dataset


def medir_consultas(env: dict[str, str], repeticiones: int = 15) -> None:
    pg_url, pg_user, pg_password, mongo_uri, mongo_db = obtener_config_conexion(env, requiere_escritura=False)
    psycopg, pymongo = importar_drivers()

    with psycopg.connect(pg_url, user=pg_user, password=pg_password, prepare_threshold=None) as pg_conn:
        with pymongo.MongoClient(mongo_uri, serverSelectionTimeoutMS=8000) as mongo_client:
            coleccion = mongo_client[mongo_db][COLECCION_MONGO]
            with pg_conn.cursor() as cur:
                cur.execute(f"SET search_path TO {SCHEMA_PG}")
                cur.execute(f"SELECT id_cliente FROM {SCHEMA_PG}.clientes ORDER BY id_cliente LIMIT 200")
                ids_cliente = [fila[0] for fila in cur.fetchall()]
                if not ids_cliente:
                    raise RuntimeError("No hay clientes cargados para medir consultas.")

                terminos = ["alvarez", "lucia", "flores", "soto", "@nso-demo.pe"]
                pruebas: dict[str, list[float]] = {
                    "pg_buscar_clientes": [],
                    "pg_listar_pedidos": [],
                    "pg_total_ventas": [],
                    "cruce_integrado_pg_mongo": [],
                }

                for i in range(repeticiones):
                    termino = f"%{terminos[i % len(terminos)]}%"
                    t0 = time.perf_counter()
                    cur.execute(
                        f"SELECT id_cliente, nombre, email FROM {SCHEMA_PG}.clientes "
                        "WHERE LOWER(nombre) LIKE LOWER(%s) OR LOWER(email) LIKE LOWER(%s) "
                        "ORDER BY nombre, id_cliente LIMIT 20 OFFSET 0",
                        (termino, termino),
                    )
                    cur.fetchall()
                    pruebas["pg_buscar_clientes"].append((time.perf_counter() - t0) * 1000)

                    offset = (i * 20) % 400
                    t0 = time.perf_counter()
                    cur.execute(
                        f"SELECT id_pedido, id_cliente, fecha_pedido, total FROM {SCHEMA_PG}.pedidos "
                        "ORDER BY fecha_pedido DESC, id_pedido DESC LIMIT 20 OFFSET %s",
                        (offset,),
                    )
                    pedidos_pag = cur.fetchall()
                    if pedidos_pag:
                        ids_ped = [p[0] for p in pedidos_pag]
                        cur.execute(
                            f"SELECT d.id_detalle, d.id_pedido, d.id_producto, pr.nombre, d.cantidad, d.subtotal "
                            f"FROM {SCHEMA_PG}.detalle_pedido d "
                            f"JOIN {SCHEMA_PG}.productos pr ON pr.id_producto = d.id_producto "
                            "WHERE d.id_pedido = ANY(%s) ORDER BY d.id_detalle ASC",
                            (ids_ped,),
                        )
                        cur.fetchall()
                    pruebas["pg_listar_pedidos"].append((time.perf_counter() - t0) * 1000)

                    t0 = time.perf_counter()
                    cur.execute(f"SELECT SUM(total) FROM {SCHEMA_PG}.pedidos")
                    cur.fetchone()
                    pruebas["pg_total_ventas"].append((time.perf_counter() - t0) * 1000)

                    cid = ids_cliente[i % len(ids_cliente)]
                    t0 = time.perf_counter()
                    cur.execute(
                        f"SELECT id_cliente, nombre, email FROM {SCHEMA_PG}.clientes WHERE id_cliente = %s",
                        (cid,),
                    )
                    cur.fetchone()
                    cur.execute(
                        f"SELECT id_pedido, fecha_pedido, total FROM {SCHEMA_PG}.pedidos "
                        "WHERE id_cliente = %s ORDER BY fecha_pedido DESC, id_pedido DESC LIMIT 20",
                        (cid,),
                    )
                    cur.fetchall()
                    cur.execute(f"SELECT SUM(total) FROM {SCHEMA_PG}.pedidos WHERE id_cliente = %s", (cid,))
                    cur.fetchone()
                    coleccion.find_one({"id_cliente": cid})
                    pruebas["cruce_integrado_pg_mongo"].append((time.perf_counter() - t0) * 1000)

    print("\nLatencias medidas (ms):")
    for nombre, muestras in pruebas.items():
        ordenadas = sorted(muestras)
        p50 = statistics.median(ordenadas)
        p95 = ordenadas[min(len(ordenadas) - 1, int(0.95 * len(ordenadas)))]
        prom = statistics.mean(ordenadas)
        print(f"  - {nombre}: prom={prom:.2f} ms | p50={p50:.2f} ms | p95={p95:.2f} ms")


def construir_parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--productos", type=int, default=100, help="Cantidad de productos (por defecto 100).")
    parser.add_argument("--clientes", type=int, default=7000, help="Cantidad de clientes (por defecto 7000).")
    parser.add_argument("--pedidos", type=int, default=14000, help="Cantidad de pedidos (por defecto 14000).")
    parser.add_argument("--detalles", type=int, default=18300, help="Cantidad de lineas detalle_pedido (18300).")
    parser.add_argument(
        "--perfiles-mongo",
        type=int,
        default=5600,
        help="Cantidad de documentos clientes_info en MongoDB (por defecto 5600).",
    )
    parser.add_argument("--seed", type=int, default=42, help="Semilla aleatoria reproducible.")
    parser.add_argument("--id-inicio", type=int, default=1, help="ID inicial para generar registros (por defecto 1).")
    parser.add_argument(
        "--salida",
        type=Path,
        default=None,
        help="Carpeta donde exportar CSV, SQL por lotes y JSON Extended JSON.",
    )
    parser.add_argument(
        "--entorno",
        type=Path,
        default=Path(".env.local"),
        help="Archivo .env con PG_ADMIN_* y MONGODB_* (por defecto .env.local).",
    )
    parser.add_argument("--cargar", action="store_true", help="Ejecuta carga directa hacia PostgreSQL y MongoDB.")
    parser.add_argument(
        "--modo",
        choices=["estricto", "append", "limpiar"],
        default="estricto",
        help="estricto exige tablas vacias; append agrega lotes; limpiar trunca antes.",
    )
    parser.add_argument("--lote", type=int, default=1000, help="Tamano de lote en carga directa (1000).")
    parser.add_argument(
        "--confirmar-nube",
        action="store_true",
        help="Confirmacion obligatoria cuando el destino es remoto (Supabase/Atlas).",
    )
    parser.add_argument(
        "--confirmar-limpieza",
        action="store_true",
        help="Confirmacion obligatoria adicional si usas --modo limpiar en destino remoto.",
    )
    parser.add_argument("--medir", action="store_true", help="Mide latencias de consultas tras conectar/cargar.")
    return parser


def main(argv: list[str] | None = None) -> int:
    parser = construir_parser()
    args = parser.parse_args(argv)

    if not args.cargar and args.salida is None and not args.medir:
        args.salida = Path(".local/datos-sinteticos")

    dataset: DatasetSintetico | None = None
    if args.cargar:
        env = cargar_archivo_entorno(args.entorno)
        dataset = ejecutar_carga_directa(args, env)
    elif args.salida is not None:
        if args.id_inicio < 1:
            raise ValueError("--id-inicio debe ser al menos 1.")
        dataset = generar_dataset(
            productos=args.productos,
            clientes=args.clientes,
            pedidos=args.pedidos,
            detalles=args.detalles,
            perfiles_mongo=args.perfiles_mongo,
            seed=args.seed,
            id_producto_inicio=args.id_inicio,
            id_cliente_inicio=args.id_inicio,
            id_pedido_inicio=args.id_inicio,
            id_detalle_inicio=args.id_inicio,
        )

    if args.salida is not None and dataset is not None:
        rutas = exportar_archivos(dataset, args.salida)
        print(f"Archivos exportados en {args.salida} ({dataset.resumen()}):")
        for ruta in rutas:
            print(f"  - {ruta}")

    if args.medir:
        env = cargar_archivo_entorno(args.entorno)
        medir_consultas(env)

    return 0


if __name__ == "__main__":
    sys.exit(main())
