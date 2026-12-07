import type { Config } from "tailwindcss";

const config: Config = {
  content: [
    "./src/app/**/*.{js,ts,jsx,tsx,mdx}",
    "./src/components/**/*.{js,ts,jsx,tsx,mdx}",
    "./src/lib/**/*.{js,ts,jsx,tsx,mdx}"
  ],
  theme: {
    extend: {
      colors: {
        tak1: {
          bg: "#060913",
          surface: "#0B1120",
          card: "#10182C",
          elevated: "#16223D",
          border: "#223254",
          blue: "#3B82F6",
          purple: "#8C7AE6",
          gold: "#F5B942"
        }
      },
      fontFamily: {
        sans: ["Vazirmatn", "Tahoma", "Arial", "sans-serif"]
      }
    }
  },
  plugins: []
};

export default config;
