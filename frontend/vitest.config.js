import { defineConfig, mergeConfig } from 'vitest/config'
import viteConfig from './vite.config.js'

// 日時の表示はブラウザのタイムゾーンで行う（R13）. テストの結果がマシンによって変わらないよう日本時間に固定する
process.env.TZ = 'Asia/Tokyo'

/**
 * 単体テスト（Vitest + Testing Library）の設定. 方針は docs/テスト計画.md.
 * API は MSW（src/test/server.js）で模擬し、バックエンドには接続しない.
 */
export default mergeConfig(
  viteConfig,
  defineConfig({
    test: {
      environment: 'jsdom',
      setupFiles: ['./src/test/setup.js'],
      include: ['src/**/*.test.{js,jsx}'],
      env: { TZ: 'Asia/Tokyo' },
      coverage: {
        provider: 'v8',
        include: ['src/**/*.{js,jsx}'],
        // テスト用の部品・起動処理・見た目だけのアイコンは対象外
        exclude: ['src/test/**', 'src/**/*.test.{js,jsx}', 'src/main.jsx', 'src/components/Icons.jsx'],
        reporter: ['text-summary', 'html'],
        // 閾値は docs/テスト計画.md 5 章. 下回ると npm run coverage が失敗する
        thresholds: {
          lines: 95,
          branches: 90,
          // 画面から切り離したロジック（関数・API 呼び出し・フック）はより高くする
          'src/{utils,api,hooks}/**': { lines: 98, branches: 95 },
        },
      },
    },
  }),
)
