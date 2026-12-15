import { cp, mkdir } from 'node:fs/promises'

const source = new URL('.', import.meta.resolve('pdfjs-dist/package.json'))
const destination = new URL('../public/pdfjs/', import.meta.url)
await mkdir(destination, { recursive: true })
for (const directory of ['cmaps', 'standard_fonts', 'wasm', 'iccs']) {
  await cp(new URL(directory, source), new URL(directory, destination), { recursive: true })
}
