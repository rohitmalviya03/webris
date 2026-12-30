/** @type {import('tailwindcss').Config} */
export default {
  content: ['./index.html', './src/**/*.{js,ts,jsx,tsx}'],
  theme: {
    extend: {
      fontFamily: {
        sans: ['"IBM Plex Sans"', 'system-ui', 'sans-serif'],
        display: ['"Familjen Grotesk"', '"IBM Plex Sans"', 'system-ui', 'sans-serif'],
      },
      colors: {
        // Steel blue, from the LabNexa RIS home page (600 = #2C6E8F, 900 = reading-room navy)
        primary: {
          50:  '#F1F7FA',
          100: '#E3EFF4',
          200: '#C7DEE8',
          300: '#9EC6D8',
          400: '#6FA9C4',
          500: '#3D86A8',
          600: '#2C6E8F',
          700: '#245C77',
          800: '#1B3446',
          900: '#13293A',
        },
        // Cool greys tuned to the ink colour #10212E
        gray: {
          50:  '#F5F7F8',
          100: '#ECF0F2',
          200: '#E0E6E9',
          300: '#CAD4D9',
          400: '#93A2AB',
          500: '#66767F',
          600: '#4E606C',
          700: '#3A4B56',
          800: '#24343F',
          900: '#10212E',
        },
      },
    },
  },
  plugins: [],
}
