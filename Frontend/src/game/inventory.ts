export interface Inventory {
  items: { name: string; quantity: number }[]
  weightKg: number
  capacityKg: number
}

export function formatInventory(inventory: Inventory): string {
  const items = inventory.items.map(({ name, quantity }) =>
    `- ${name.replace(/\s+/g, ' ').trim()} × ${quantity}`,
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
