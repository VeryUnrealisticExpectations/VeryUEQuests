import type { PreparedAssets } from 'block-model-renderer'

const size = 64
const modelFields = new Set(['parent', 'textures', 'display', 'gui_light'])
const referenceFields = new Set(['model', 'type', 'version'])
const pngCritical = new Set(['IHDR', 'PLTE', 'IDAT', 'IEND'])
const imageMetadata = new Set(['iCCP', 'sRGB', 'gAMA', 'cHRM', 'cICP', 'mDCv', 'cLLi', 'eXIf', 'acTL', 'fcTL', 'fdAT'])
const decoder = new TextDecoder()

function fields(value: unknown): Record<string, unknown> | undefined {
  return value && typeof value === 'object' && !Array.isArray(value) ? value as Record<string, unknown> : undefined
}

function assetPath(id: string, directory: string, extension: string): string | undefined {
  const match = id.match(/^(?:([a-z0-9_.-]+):)?([a-z0-9_./-]+)$/)
  if (!match || match[2].split('/').some(segment => !segment || segment === '.' || segment === '..')) {
    return undefined
  }
  return `assets/${match[1] ?? 'minecraft'}/${directory}/${match[2]}.${extension}`
}

function identityTransform(value: unknown): boolean {
  if (value === undefined) {
    return true
  }
  const transform = fields(value)
  return !!transform && Object.entries(transform).every(([key, vector]) =>
    (key === 'rotation' || key === 'translation' || key === 'scale') &&
    Array.isArray(vector) && vector.length === 3 && vector.every(axis => axis === (key === 'scale' ? 1 : 0)))
}

function plainPng(bytes: Uint8Array): boolean {
  if (bytes.byteLength < 33 || bytes.byteLength > 256 * 1024) {
    return false
  }
  const data = new DataView(bytes.buffer, bytes.byteOffset, bytes.byteLength)
  if (data.getUint32(0) !== 0x89504e47 || data.getUint32(4) !== 0x0d0a1a0a ||
      data.getUint32(8) !== 13 || data.getUint32(12) !== 0x49484452) {
    return false
  }
  const width = data.getUint32(16)
  if (!width || width !== data.getUint32(20) || size % width !== 0) {
    return false
  }
  for (let offset = 8; offset + 12 <= bytes.byteLength;) {
    const length = data.getUint32(offset)
    const kind = String.fromCharCode(...bytes.subarray(offset + 4, offset + 8))
    const critical = (bytes[offset + 4] & 0x20) === 0
    offset += length + 12
    if (offset > bytes.byteLength || imageMetadata.has(kind) || (critical && !pngCritical.has(kind))) {
      return false
    }
    if (kind === 'IEND') {
      return length === 0 && offset === bytes.byteLength
    }
  }
  return false
}

export async function flatItemThumbnail(renderer: typeof import('block-model-renderer'), assets: PreparedAssets,
  id: string, version: string): Promise<string | undefined> {
  // The renderer changes atlas membership rules in later game versions.
  if (version !== '1.21.1') {
    return undefined
  }
  try {
    const models = await renderer.parseItemDefinition(assets, id, { display: { type: 'fallback', display: 'gui' } })
    const reference = typeof models[0] === 'string' ? { model: models[0] } : fields(models[0])
    if (models.length !== 1 || typeof reference?.model !== 'string' ||
        Object.keys(reference).some(key => !referenceFields.has(key))) {
      return undefined
    }

    let name = reference.model
    let layer: string | undefined
    for (let depth = 0; depth < 8; depth++) {
      const path = assetPath(name, 'models', 'json')
      const bytes = path && await renderer.readFile(path, assets)
      const model = bytes instanceof Uint8Array ? fields(JSON.parse(decoder.decode(bytes))) : undefined
      const display = fields(model?.display)
      if (!model || Object.keys(model).some(key => !modelFields.has(key)) || typeof model.parent !== 'string' ||
          (model.gui_light !== undefined && model.gui_light !== 'front') ||
          (model.display !== undefined && !display) || !identityTransform(display?.gui)) {
        return undefined
      }
      if (model.textures !== undefined) {
        const textures = fields(model.textures)
        if (!textures || Object.keys(textures).some(key => key !== 'layer0') ||
            (textures.layer0 !== undefined && typeof textures.layer0 !== 'string')) {
          return undefined
        }
        if (typeof textures.layer0 === 'string') {
          layer ??= textures.layer0
        }
      }
      if (model.parent === 'builtin/generated') {
        break
      }
      if (depth === 7) {
        return undefined
      }
      name = model.parent
    }

    const path = layer && assetPath(layer, 'textures', 'png')
    const bytes = path && await renderer.readFile(path, assets)
    if (!path || !(bytes instanceof Uint8Array) || !plainPng(bytes) || await renderer.readFile(path + '.mcmeta', assets)) {
      return undefined
    }
    const texture = await renderer.readTexture(path, assets)
    if (!texture) {
      return undefined
    }
    const image = texture.image
    try {
      if (texture.animated || texture.meta || image.width !== image.height || size % image.width !== 0) {
        return undefined
      }
      const canvas = document.createElement('canvas')
      canvas.width = canvas.height = size
      const context = canvas.getContext('2d', { willReadFrequently: true })
      if (!context) {
        return undefined
      }
      context.imageSmoothingEnabled = false
      context.drawImage(image, 0, 0, size, size)
      const pixels = context.getImageData(0, 0, size, size).data
      for (let offset = 3; offset < pixels.length; offset += 4) {
        if (pixels[offset] !== 0 && pixels[offset] !== 255) {
          return undefined
        }
      }
      return canvas.toDataURL('image/png')
    } finally {
      if ('close' in image) {
        image.close()
      }
    }
  } catch {
    return undefined
  }
}
