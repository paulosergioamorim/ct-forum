import { adapterOas } from '@kubb/adapter-oas'
import { pluginFetch } from '@kubb/plugin-fetch'
import { pluginReactQuery } from '@kubb/plugin-react-query'
import { pluginTs } from '@kubb/plugin-ts'
import { pluginZod } from '@kubb/plugin-zod'
import { defineConfig } from 'kubb/config'

export default defineConfig({
  input: '../api/openapi.json',
  output: { path: './src/api/generated', clean: true },
  adapter: adapterOas({ integerType: 'number' }),
  plugins: [
    pluginTs(),
    pluginZod({ mini: true }),
    pluginFetch({ importPath: '../../client' }),
    pluginReactQuery({ hooks: true }),
  ],
})
