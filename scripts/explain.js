const queries = [
  { label: 'broad-active', filter: { active: true } },
  { label: 'category-active', filter: { active: true, category: 'TOOLS' } },
  { label: 'literal-prefix-category', filter: { active: true, category: 'TOOLS', nameKey: { $gte: 'alpha', $lt: 'alphb' } } },
];

for (const query of queries) {
  print(`\n--- ${query.label}: page query ---`);
  printjson(db.products.find(query.filter, { name: 1, category: 1, priceCents: 1 })
    .collation({ locale: 'simple' })
    .sort({ nameKey: 1, _id: 1 })
    .skip(0)
    .limit(20)
    .explain('executionStats'));
  print(`\n--- ${query.label}: exact count plan ---`);
  printjson(db.products.explain('executionStats').aggregate([
    { $match: query.filter },
    { $count: 'total' },
  ], { collation: { locale: 'simple' } }));
}
