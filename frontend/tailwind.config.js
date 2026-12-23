/** @type {import('tailwindcss').Config} */
module.exports = {
  content: ["./src/**/*.{html,ts}"],
  theme: {
    extend: {
      colors: {
        brand: {
          green: "#006B4F",
          "green-dark": "#00533D",
          "green-light": "#E8F4F0",
          navy: "#102A43",
          electric: "#B7E34B",
          bg: "#FFFFFF",
          surface: "#F5F7F9",
          text: "#182230",
          muted: "#475467",
          border: "#E4E7EC"
        }
      },
      fontFamily: {
        sans: ["Inter", "Manrope", "system-ui", "-apple-system", "sans-serif"]
      }
    }
  },
  plugins: []
};
