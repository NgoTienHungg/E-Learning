/** @type {import('tailwindcss').Config} */
module.exports = {
  content: ["./src/**/*.{html,ts}"],
  theme: {
    extend: {
      colors: {
        ink: "#13222B",
        leaf: "#1B6353",
        coral: "#CF5A3C",
        paper: "#F8F7F2",
        studio: "#FFFFFF",
        hairline: "#E5E0D5",
        muted: "#667279"
      },
      fontFamily: {
        sans: ["Roboto", "Arial", "sans-serif"],
        display: ["Roboto", "Arial", "sans-serif"]
      }
    }
  },
  plugins: []
};