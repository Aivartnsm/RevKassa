// Totals of the sales report rows that are shown. Same rules as the server: cost and margin only over products whose
// every unit has a purchase price (costCents !== null); the others count in unitsWithoutCost.
export function reportTotals(products) {
  const withCost = products.filter(product => product.costCents !== null)
  return {
    totalQuantity: sum(products, product => product.quantity),
    totalRevenueCents: sum(products, product => product.revenueCents),
    totalCostCents: sum(withCost, product => product.costCents),
    totalMarginCents: sum(withCost, product => product.marginCents),
    revenueWithCostCents: sum(withCost, product => product.revenueCents),
    unitsWithoutCost: sum(products, product => product.unitsWithoutCost)
  }
}

function sum(items, valueOf) {
  return items.reduce((total, item) => total + valueOf(item), 0)
}
