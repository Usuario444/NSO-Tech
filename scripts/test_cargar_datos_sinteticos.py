"""Pruebas unitarias para la generacion, validacion y exportacion de datos sinteticos."""

from __future__ import annotations

import argparse
import csv
import datetime as dt
from decimal import Decimal
import json
from pathlib import Path
import sqlite3
import sys
import tempfile
import unittest
from unittest import mock

from bson import json_util
import psycopg.errors
import pymongo.errors

SCRIPTS_DIR = Path(__file__).resolve().parent
if str(SCRIPTS_DIR) not in sys.path:
    sys.path.insert(0, str(SCRIPTS_DIR))

import cargar_datos_sinteticos as gen  # noqa: E402


class CargarDatosSinteticosTest(unittest.TestCase):
    def test_distribucion_por_defecto_45000_e_integridad(self) -> None:
        dataset = gen.generar_dataset(
            productos=100,
            clientes=7000,
            pedidos=14000,
            detalles=18300,
            perfiles_mongo=5600,
            seed=42,
        )
        resumen = dataset.resumen()
        self.assertEqual(
            resumen,
            {
                "productos": 100,
                "clientes": 7000,
                "pedidos": 14000,
                "detalle_pedido": 18300,
                "clientes_info": 5600,
                "total": 45000,
            },
        )

        # Unicidad, longitudes y checks SQL
        emails = set()
        clientes_por_id = {}
        for c in dataset.clientes:
            self.assertGreaterEqual(c["id_cliente"], 1)
            self.assertLessEqual(c["id_cliente"], 7000)
            self.assertLessEqual(len(c["nombre"]), 150)
            self.assertLessEqual(len(c["email"]), 150)
            self.assertNotIn(c["email"], emails)
            emails.add(c["email"])
            if c["telefono"] is not None:
                self.assertLessEqual(len(c["telefono"]), 20)
            clientes_por_id[c["id_cliente"]] = c

        productos_por_id = {}
        for p in dataset.productos:
            self.assertGreaterEqual(p["id_producto"], 1)
            self.assertLessEqual(p["id_producto"], 100)
            self.assertLessEqual(len(p["nombre"]), 100)
            self.assertGreaterEqual(p["precio"], Decimal("0.00"))
            productos_por_id[p["id_producto"]] = p

        totales_calculados: dict[int, Decimal] = {}
        lineas_por_pedido: dict[int, int] = {}
        pedidos_por_id = {p["id_pedido"]: p for p in dataset.pedidos}

        for p in dataset.pedidos:
            self.assertIn(p["id_cliente"], clientes_por_id)
            self.assertGreaterEqual(p["fecha_pedido"], clientes_por_id[p["id_cliente"]]["fecha_registro"])
            self.assertGreaterEqual(p["total"], Decimal("0.00"))

        for d in dataset.detalles:
            self.assertIn(d["id_pedido"], pedidos_por_id)
            self.assertIn(d["id_producto"], productos_por_id)
            self.assertGreater(d["cantidad"], 0)
            self.assertEqual(
                d["subtotal"],
                (d["precio_unitario"] * Decimal(d["cantidad"])).quantize(Decimal("0.01")),
            )
            totales_calculados[d["id_pedido"]] = (
                totales_calculados.get(d["id_pedido"], Decimal("0.00")) + d["subtotal"]
            )
            lineas_por_pedido[d["id_pedido"]] = lineas_por_pedido.get(d["id_pedido"], 0) + 1

        for id_pedido, pedido in pedidos_por_id.items():
            self.assertGreaterEqual(lineas_por_pedido.get(id_pedido, 0), 1)
            self.assertEqual(pedido["total"], totales_calculados[id_pedido].quantize(Decimal("0.01")))

        # Existe al menos un cliente frecuente con >20 pedidos para ejercitar paginacion integrada
        conteo_por_cliente: dict[int, int] = {}
        for p in dataset.pedidos:
            conteo_por_cliente[p["id_cliente"]] = conteo_por_cliente.get(p["id_cliente"], 0) + 1
        self.assertGreater(max(conteo_por_cliente.values()), 20)

        # Verifica clientes ancla (100, 300) con pedidos y perfil MongoDB, y que siga habiendo clientes sin pedidos
        self.assertGreaterEqual(conteo_por_cliente.get(100, 0), 1)
        self.assertGreaterEqual(conteo_por_cliente.get(300, 0), 1)
        clientes_sin_pedidos = len(clientes_por_id) - len(conteo_por_cliente)
        self.assertGreater(clientes_sin_pedidos, 200)

        # Coherencia MongoDB 1:1 y consistencia entre pedidos reales y comentarios
        pedidos_por_cliente: dict[int, list[dt.date]] = {}
        for p in dataset.pedidos:
            pedidos_por_cliente.setdefault(p["id_cliente"], []).append(p["fecha_pedido"])
        for fechas_cli in pedidos_por_cliente.values():
            fechas_cli.sort()

        ids_mongo = {doc["id_cliente"] for doc in dataset.perfiles_mongo}
        self.assertEqual(len(ids_mongo), 5600)
        self.assertIn(100, ids_mongo)
        self.assertIn(300, ids_mongo)
        docs_por_id = {doc["id_cliente"]: doc for doc in dataset.perfiles_mongo}
        self.assertGreaterEqual(len(docs_por_id[100]["comentarios"]), 1)
        self.assertGreaterEqual(len(docs_por_id[300]["comentarios"]), 1)
        self.assertTrue(ids_mongo.issubset(set(clientes_por_id.keys())))
        for doc in dataset.perfiles_mongo:
            self.assertEqual(set(doc.keys()), {"id_cliente", "comentarios", "preferencias"})
            self.assertIsInstance(doc["id_cliente"], int)
            self.assertIsInstance(doc["preferencias"]["notificaciones"], bool)
            fechas_ped = pedidos_por_cliente.get(doc["id_cliente"], [])
            for com in doc["comentarios"]:
                self.assertEqual(set(com.keys()), {"texto", "fecha"})
                self.assertIs(com["fecha"].tzinfo, dt.timezone.utc)
                if not fechas_ped:
                    self.assertIn(com["texto"], gen.COMENTARIOS_PRECOMPRA)
                elif com["texto"] in gen.COMENTARIOS_RECURRENTE:
                    self.assertGreaterEqual(len(fechas_ped), 2)
                    self.assertGreaterEqual(com["fecha"].date(), fechas_ped[1])
                elif com["texto"] in gen.COMENTARIOS_COMPRA:
                    self.assertGreaterEqual(com["fecha"].date(), fechas_ped[0])

    def test_reproducibilidad_y_lote_append_sin_colisiones(self) -> None:
        a = gen.generar_dataset(productos=10, clientes=50, pedidos=80, detalles=120, perfiles_mongo=40, seed=7)
        b = gen.generar_dataset(productos=10, clientes=50, pedidos=80, detalles=120, perfiles_mongo=40, seed=7)
        self.assertEqual(a.clientes, b.clientes)
        self.assertEqual(a.pedidos, b.pedidos)

        c = gen.generar_dataset(
            productos=10,
            clientes=50,
            pedidos=80,
            detalles=120,
            perfiles_mongo=40,
            seed=107,
            id_producto_inicio=200,
            id_cliente_inicio=200,
            id_pedido_inicio=200,
            id_detalle_inicio=250,
            etiqueta_lote="b200",
        )
        self.assertTrue({x["email"] for x in a.clientes}.isdisjoint({x["email"] for x in c.clientes}))
        self.assertTrue(
            {x["id_cliente"] for x in a.clientes}.isdisjoint({x["id_cliente"] for x in c.clientes})
        )

    def test_exportacion_csv_sql_y_extended_json(self) -> None:
        dataset = gen.generar_dataset(
            productos=12,
            clientes=30,
            pedidos=45,
            detalles=65,
            perfiles_mongo=24,
            seed=99,
        )
        with tempfile.TemporaryDirectory() as tmp:
            carpeta = Path(tmp)
            rutas = gen.exportar_archivos(dataset, carpeta)
            self.assertEqual(len(rutas), 6)

            with (carpeta / "02_clientes.csv").open("r", encoding="utf-8", newline="") as f:
                filas_cli = list(csv.DictReader(f))
            self.assertEqual(len(filas_cli), 30)
            self.assertEqual(filas_cli[0]["id_cliente"], "1")

            # Verifica Extended JSON v2 compatible con bson.json_util / Compass / mongoimport
            texto_json = (carpeta / "05_clientes_info.json").read_text(encoding="utf-8")
            crudo = json.loads(texto_json)
            self.assertEqual(len(crudo), 24)
            self.assertIn("$numberInt", crudo[0]["id_cliente"])
            docs_bson = json_util.loads(texto_json)
            self.assertEqual(docs_bson[0]["id_cliente"], dataset.perfiles_mongo[0]["id_cliente"])
            for doc in docs_bson:
                for com in doc["comentarios"]:
                    self.assertIsInstance(com["fecha"], dt.datetime)

            # Ejecuta las sentencias INSERT del SQL generado contra SQLite en memoria (sin setval/search_path)
            sql_texto = (carpeta / "00_cargar_postgresql.sql").read_text(encoding="utf-8")
            self.assertIn("SET LOCAL search_path TO ecommerce;", sql_texto)
            self.assertIn("pg_get_serial_sequence('ecommerce.clientes', 'id_cliente')", sql_texto)

            sentencias_insert = [
                stmt.replace("ecommerce.", "")
                for stmt in sql_texto.split(";\n")
                if stmt.lstrip().startswith("INSERT INTO ecommerce.")
            ]
            self.assertEqual(len(sentencias_insert), 4)
            con = sqlite3.connect(":memory:")
            con.executescript(
                """
                CREATE TABLE productos (id_producto INT PRIMARY KEY, nombre TEXT, precio NUMERIC);
                CREATE TABLE clientes (id_cliente INT PRIMARY KEY, nombre TEXT, email TEXT UNIQUE, telefono TEXT, fecha_registro TEXT);
                CREATE TABLE pedidos (id_pedido INT PRIMARY KEY, id_cliente INT, fecha_pedido TEXT, total NUMERIC);
                CREATE TABLE detalle_pedido (id_detalle INT PRIMARY KEY, id_pedido INT, id_producto INT, cantidad INT, precio_unitario NUMERIC, subtotal NUMERIC);
                """
            )
            for stmt in sentencias_insert:
                con.execute(stmt)
            self.assertEqual(con.execute("SELECT COUNT(*) FROM productos").fetchone()[0], 12)
            self.assertEqual(con.execute("SELECT COUNT(*) FROM clientes").fetchone()[0], 30)
            self.assertEqual(con.execute("SELECT COUNT(*) FROM pedidos").fetchone()[0], 45)
            self.assertEqual(con.execute("SELECT COUNT(*) FROM detalle_pedido").fetchone()[0], 65)
            con.close()

    def test_candados_seguridad_nube_y_rol_lectura(self) -> None:
        pg_local = "postgresql://127.0.0.1:55432/ecommerce_db"
        mongo_local = "mongodb://127.0.0.1:57017/ecommerce_db"
        pg_cloud = "postgresql://aws-0-us-east-1.pooler.supabase.com:5432/postgres?sslmode=verify-full"
        mongo_cloud = "mongodb+srv://cluster0.abcde.mongodb.net/ecommerce_db"

        self.assertFalse(gen.validar_destino_seguro(pg_local, mongo_local, False, "estricto", False))
        with self.assertRaises(PermissionError):
            gen.validar_destino_seguro(pg_cloud, mongo_cloud, False, "estricto", False)
        with self.assertRaises(PermissionError):
            gen.validar_destino_seguro(pg_cloud, mongo_cloud, True, "limpiar", False)
        self.assertTrue(gen.validar_destino_seguro(pg_cloud, mongo_cloud, True, "limpiar", True))

        enmascarado = gen.enmascarar_destino("mongodb+srv://user:secreto@cluster0.mongodb.net/ecommerce_db")
        self.assertNotIn("secreto", enmascarado)
        self.assertNotIn("user", enmascarado)

        with self.assertRaises(PermissionError):
            gen.obtener_config_conexion({
                "PG_URL": "jdbc:postgresql://127.0.0.1:55432/ecommerce_db",
                "PG_USER": "ecommerce_app",
                "PG_PASSWORD": "x",
                "MONGODB_URI": mongo_local,
            })

        norm = gen.normalizar_pg_url(
            "jdbc:postgresql://pooler.supabase.com:5432/postgres?sslmode=verify-full&sslrootcert=C:\\certs\\ca.crt&currentSchema=ecommerce&connectTimeout=5&socketTimeout=12"
        )
        self.assertTrue(norm.startswith("postgresql://"))
        self.assertIn("sslrootcert=C:/certs/ca.crt", norm)
        self.assertNotIn("currentSchema", norm)
        self.assertNotIn("socketTimeout", norm)

    def test_flujo_carga_directa_simulada_estricto_y_append(self) -> None:
        env_local = {
            "PG_ADMIN_URL": "jdbc:postgresql://127.0.0.1:55432/ecommerce_db?sslmode=disable",
            "PG_ADMIN_USER": "ecommerce_admin",
            "PG_ADMIN_PASSWORD": "local-pass-no-secreto",
            "MONGODB_URI": "mongodb://127.0.0.1:57017/ecommerce_db",
        }
        ejecutados_sql: list[str] = []
        mongo_insertados: list[dict] = []

        class FakeCursor:
            def __init__(self, counts: tuple[int, int, int, int], maxes: tuple[int, int, int, int]):
                self.counts = counts
                self.maxes = maxes
                self.last_query = ""

            def __enter__(self):
                return self

            def __exit__(self, *args):
                return False

            def execute(self, sql: str, params=None):
                self.last_query = " ".join(sql.split())
                ejecutados_sql.append(self.last_query)

            def fetchone(self):
                if "COUNT(*)" in self.last_query:
                    return self.counts
                if "MAX(id_producto)" in self.last_query:
                    return self.maxes
                return (1,)

        class FakePgConn:
            def __init__(self, counts, maxes):
                self.counts = counts
                self.maxes = maxes
                self.committed = False

            def __enter__(self):
                return self

            def __exit__(self, *args):
                return False

            def cursor(self):
                return FakeCursor(self.counts, self.maxes)

            def commit(self):
                self.committed = True

        class FakeColeccion:
            def __init__(self, count_inicial: int, max_cli_inicial: int | None):
                self.count_inicial = count_inicial
                self.max_cli_inicial = max_cli_inicial
                self.bulk_ops: list = []

            def count_documents(self, _filtro):
                return self.count_inicial

            def find(self, _filtro=None, _proj=None):
                return [{"_id": f"oid-{i}"} for i in range(self.count_inicial)]

            def find_one(self, sort=None, projection=None):
                if self.max_cli_inicial is None:
                    return None
                return {"id_cliente": self.max_cli_inicial}

            def delete_many(self, _filtro):
                return None

            def bulk_write(self, ops, ordered=False):
                self.bulk_ops.extend(ops)

            def index_information(self):
                return {"id_cliente_1": {"key": [("id_cliente", 1)], "unique": True}}

            def insert_many(self, docs, ordered=False):
                mongo_insertados.extend(docs)

        class FakeDatabase:
            def __init__(self, col):
                self.col = col

            def command(self, _cmd):
                return {"ok": 1}

            def __getitem__(self, name):
                if name == gen.COLECCION_MONGO:
                    return self.col
                raise KeyError(name)

        class FakeMongoClient:
            def __init__(self, col):
                self.db = FakeDatabase(col)
                self.admin = mock.MagicMock()

            def __enter__(self):
                return self

            def __exit__(self, *args):
                return False

            def __getitem__(self, _name):
                return self.db

        fake_pg = FakePgConn((0, 0, 0, 0), (99, 99, 99, 99))
        fake_col = FakeColeccion(0, None)
        fake_psycopg = mock.MagicMock()
        fake_psycopg.errors = psycopg.errors
        fake_psycopg.connect.return_value = fake_pg
        fake_pymongo = mock.MagicMock()
        fake_pymongo.errors = pymongo.errors
        fake_pymongo.MongoClient.return_value = FakeMongoClient(fake_col)

        args = argparse.Namespace(
            productos=5,
            clientes=10,
            pedidos=15,
            detalles=20,
            perfiles_mongo=8,
            seed=42,
            id_inicio=1,
            lote=4,
            modo="estricto",
            confirmar_nube=False,
            confirmar_limpieza=False,
        )
        with mock.patch.object(gen, "importar_drivers", return_value=(fake_psycopg, fake_pymongo)):
            ds = gen.ejecutar_carga_directa(args, env_local)

        self.assertTrue(fake_pg.committed)
        self.assertEqual(len(mongo_insertados), 8)
        self.assertEqual(ds.clientes[0]["id_cliente"], 1)
        self.assertTrue(any("SELECT setval(pg_get_serial_sequence('ecommerce.clientes'" in q for q in ejecutados_sql))

        # Verifica modo append cuando ya hay datos hasta id=120
        mongo_insertados.clear()
        fake_pg_append = FakePgConn((5, 10, 15, 20), (5, 10, 15, 20))
        fake_col_append = FakeColeccion(8, 120)
        fake_psycopg.connect.return_value = fake_pg_append
        fake_pymongo.MongoClient.return_value = FakeMongoClient(fake_col_append)
        args.modo = "append"
        with mock.patch.object(gen, "importar_drivers", return_value=(fake_psycopg, fake_pymongo)):
            ds_append = gen.ejecutar_carga_directa(args, env_local)
        self.assertEqual(ds_append.clientes[0]["id_cliente"], 121)
        self.assertEqual(mongo_insertados[0]["id_cliente"], 121)

        # Verifica tolerancia cuando MongoDB no tiene permiso listIndexes (OperationFailure)
        mongo_insertados.clear()
        fake_pg_sin_idx = FakePgConn((0, 0, 0, 0), (0, 0, 0, 0))
        fake_col_sin_idx = FakeColeccion(0, None)
        fake_col_sin_idx.index_information = mock.MagicMock(
            side_effect=pymongo.errors.OperationFailure("not allowed listIndexes", code=8000)
        )
        fake_psycopg.connect.return_value = fake_pg_sin_idx
        fake_pymongo.MongoClient.return_value = FakeMongoClient(fake_col_sin_idx)
        args.modo = "estricto"
        with mock.patch.object(gen, "importar_drivers", return_value=(fake_psycopg, fake_pymongo)):
            ds_sin_idx = gen.ejecutar_carga_directa(args, env_local)
        self.assertEqual(len(ds_sin_idx.perfiles_mongo), 8)
        self.assertEqual(len(mongo_insertados), 8)

        # Verifica reemplazo en sitio cuando delete_many falla por falta de permiso remove
        mongo_insertados.clear()
        fake_pg_limpiar = FakePgConn((5, 10, 15, 20), (5, 10, 15, 20))
        fake_col_limpiar = FakeColeccion(8, 7099)
        fake_col_limpiar.delete_many = mock.MagicMock(
            side_effect=pymongo.errors.OperationFailure("not allowed remove", code=8000)
        )
        fake_psycopg.connect.return_value = fake_pg_limpiar
        fake_pymongo.MongoClient.return_value = FakeMongoClient(fake_col_limpiar)
        fake_pymongo.UpdateOne = pymongo.UpdateOne
        fake_pymongo.ReplaceOne = pymongo.ReplaceOne
        args.modo = "limpiar"
        with mock.patch.object(gen, "importar_drivers", return_value=(fake_psycopg, fake_pymongo)):
            ds_reemplazo = gen.ejecutar_carga_directa(args, env_local)
        self.assertEqual(ds_reemplazo.clientes[0]["id_cliente"], 1)
        self.assertEqual(len(fake_col_limpiar.bulk_ops), 16)
        self.assertEqual(len(mongo_insertados), 0)


if __name__ == "__main__":
    unittest.main()
