export interface InventoryView {
  items: { key: string; name: string; amount: number; weightKg: number }[]
  weightKg: number
  capacityKg: number
}

export function formatInventory(inventory: InventoryView): string {
  const items = inventory.items.map(({ name, amount }) =>
    `- ${name.replace(/\s+/g, ' ').trim()} × ${amount}`,
  )
  const rows = [
    'Inventory',
    ...(items.length > 0 ? items : ['(empty)']),
    `Weight: ${inventory.weightKg} / ${inventory.capacityKg} kg`,
  ]
  const width = Math.max(...rows.map((row) => row.length))
  const border = `+-${'-'.repeat(width)}-+`

  return [border, ...rows.map((row) => `| ${row.padEnd(width)} |`), border].join('\n')
}
