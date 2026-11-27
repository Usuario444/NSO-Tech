{
  const coleccion = db.getSiblingDB('ecommerce_db').clientes_info;
  const perfiles = EJSON.parse(cat('scripts/demo_perfiles.json'), { relaxed: false });
  for (const perfil of perfiles) {
    coleccion.updateOne({ id_cliente: perfil.id_cliente }, { $setOnInsert: perfil }, { upsert: true });
  }
}
