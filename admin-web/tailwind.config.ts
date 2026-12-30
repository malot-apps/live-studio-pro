import type { Config } from 'tailwindcss';

const config: Config = {
  content: ['./src/**/*.{js,ts,jsx,tsx,mdx}'],
  theme: {
    extend: {
      colors: {
        obsidian: '#0A0D12',
        console: '#11161F',
        'console-high': '#18202C',
        'console-border': '#263143',
        cyan: { signal: '#00D4FF' },
      },
    },
  },
  plugins: [],
};
export default config;
