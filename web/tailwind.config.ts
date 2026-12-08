import type { Config } from 'tailwindcss';

const config: Config = {
  content: [
    './src/pages/**/*.{js,ts,jsx,tsx,mdx}',
    './src/components/**/*.{js,ts,jsx,tsx,mdx}',
    './src/app/**/*.{js,ts,jsx,tsx,mdx}',
  ],
  theme: {
    extend: {
      colors: {
        paper: {
          50: '#FAF9F5',
          100: '#F6F4EF',
          200: '#EDEAE3',
          300: '#DFDBD2',
        },
        ink: {
          500: '#5A626D',
          700: '#343B44',
          800: '#252B33',
          900: '#1F242B',
          950: '#14171C',
        },
        umber: {
          100: '#F4ECE1',
          700: '#8A5A2B',
        },
      },
      fontFamily: {
        sans: ['var(--font-inter)', 'system-ui', 'sans-serif'],
        mono: ['var(--font-mono)', 'ui-monospace', 'monospace'],
      },
    },
  },
  plugins: [],
};

export default config;
