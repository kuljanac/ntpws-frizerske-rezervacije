import { fileURLToPath } from 'node:url'
import SwaggerParser from '@apidevtools/swagger-parser'

const api = await SwaggerParser.validate(fileURLToPath(new URL('../../docs/openapi.yaml', import.meta.url)))
console.log('OpenAPI ' + api.openapi + ': ' + Object.keys(api.paths).length + ' putanja validirano.')
