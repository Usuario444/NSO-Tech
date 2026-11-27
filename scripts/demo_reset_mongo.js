if (db.getMongo().host !== '127.0.0.1:57017' || process.env.BD2_RESET_LOCAL !== 'CONFIRMAR') {
  throw new Error('La limpieza requiere la instancia local de demostración y confirmación explícita.');
}
db.getSiblingDB('ecommerce_db').clientes_info.deleteMany({});
