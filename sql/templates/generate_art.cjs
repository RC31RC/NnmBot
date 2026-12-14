// 生成模板用的小型透明 WebP。需要 Node.js、Playwright 和 Chromium。
// node sql/templates/generate_art.cjs commands | ranks
const fs = require('node:fs/promises')
const path = require('node:path')
const { execFileSync } = require('node:child_process')
const { chromium } = require(process.env.PLAYWRIGHT_MODULE || 'playwright')

const officialOrigin = 'https://content.warframe.com/PublicExport'
const commandAsset = /^[a-z][a-z0-9-]*(?::[a-z][a-z0-9-]*)?$/
const gameImage = /^\/Lotus\/[\w/.-]+\.png![\w+-]+$/
const builtInOutput = path.resolve(__dirname, 'art')

async function resized(page, png, mode) {
  return page.evaluate(async ({ input, mode }) => {
    const image = new Image()
    image.src = input
    await image.decode()
    const source = document.createElement('canvas')
    source.width = image.width
    source.height = image.height
    const sourceContext = source.getContext('2d')
    sourceContext.drawImage(image, 0, 0)
    const sourcePixels = sourceContext.getImageData(0, 0, image.width, image.height).data
    let left = image.width
    let top = image.height
    let right = -1
    let bottom = -1
    for (let y = 0; y < image.height; y++) {
      for (let x = 0; x < image.width; x++) {
        if (sourcePixels[(y * image.width + x) * 4 + 3] < 48) continue
        left = Math.min(left, x)
        right = Math.max(right, x)
        top = Math.min(top, y)
        bottom = Math.max(bottom, y)
      }
    }
    if (right < left || bottom < top) throw new Error('Image has no visible artwork')
    const width = right - left + 1
    const height = bottom - top + 1
    const edge = mode === 'ranks' ? 92 : 112
    const scale = (edge - 8) / Math.max(width, height)
    const output = document.createElement('canvas')
    output.width = edge
    output.height = edge
    const context = output.getContext('2d')
    context.imageSmoothingQuality = 'high'
    context.drawImage(source, left, top, width, height,
      (output.width - width * scale) / 2, (output.height - height * scale) / 2, width * scale, height * scale)
    if (mode === 'ranks') {
      const pixels = context.getImageData(0, 0, edge, edge)
      for (let index = 0; index < pixels.data.length; index += 4) {
        // 用透明度保留轮廓切口和凹面，主题为裂面着色。
        const tone = Math.max(pixels.data[index], pixels.data[index + 1], pixels.data[index + 2])
        pixels.data[index] = pixels.data[index + 1] = pixels.data[index + 2] = 255
        pixels.data[index + 3] *= 0.52 + 0.48 * tone / 255
      }
      context.putImageData(pixels, 0, 0)
    }
    const quality = mode === 'ranks' ? .80 : .78
    return output.toDataURL('image/webp', quality).split(',')[1]
  }, { input: 'data:image/png;base64,' + png.toString('base64'), mode })
}

async function generate() {
  const [mode] = process.argv.slice(2)
  if (!['commands', 'ranks'].includes(mode)) {
    throw new Error('Expected commands or ranks')
  }
  const executablePath = process.env.TEMPLATE_ART_CHROME
  const browser = await chromium.launch(executablePath ? { executablePath } : {})
  try {
    const page = await browser.newPage()
    const output = mode === 'ranks' ? path.join(__dirname, 'ranking-art') : builtInOutput
    const manifest = path.join(__dirname, mode === 'ranks' ? 'ranking-art/source.tsv' : 'command-art.tsv')
    const rows = (await fs.readFile(manifest, 'utf8')).trim().split('\n').slice(1)
    const converted = new Map()
    await fs.mkdir(output, { recursive: true })
    for (const row of rows) {
      const [key, source] = row.split('\t')
      if (!commandAsset.test(key) || !gameImage.test(source)) throw new Error(`Invalid PublicExport reference ${key}`)
      const fileKey = key.replace(':', '_')
      if (!converted.has(source)) {
        const sourceDirectory = process.env.TEMPLATE_ART_SOURCE_DIR
        const png = sourceDirectory
          ? await fs.readFile(path.join(sourceDirectory, fileKey + '.source.png'))
          : execFileSync('curl', ['--fail', '--silent', '--show-error', '--max-time', '20',
            officialOrigin + source], { maxBuffer: 6 * 1024 * 1024 })
        converted.set(source, Buffer.from(await resized(page, png, mode), 'base64'))
      }
      await fs.writeFile(path.join(output, fileKey + '.webp'), converted.get(source))
    }
    process.stdout.write(`Wrote ${rows.length} assets using ${converted.size} originals\n`)
  } finally {
    await browser.close()
  }
}

generate().catch(error => {
  console.error(error)
  process.exitCode = 1
})
