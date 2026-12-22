const INK = "#33261a", CREAM = "#fff6e8";

// Each clue needs a scene file named after its art, such as clock.py with a scene() function.
const clue = (art, bg, fg) => ({ art, bg, fg, title: "", more: "", short: "", crop: [540, 850, 700] });

export default {
  answer: { name: "", art: "", avoid: [] },
  cover: { bg: "#d98c59", fg: INK, title: "Can you name this country?", more: "5 clues. Each one gets easier." },
  clues: [
    clue("clue1", "#fac775", INK),
    clue("clue2", "#2a6173", CREAM),
    clue("clue3", "#f5c4b3", INK),
    clue("clue4", "#34be82", INK),
    { ...clue("clue5", "#8066cc", CREAM), shade: true },
  ],
  recap: { bg: "#faf5ed", fg: INK, title: "Got it yet?" },
  end: { bg: "#1a2640", fg: CREAM, title: "What’s your guess?", more: "Comment the country and the clue that gave it away.", follow: "Follow <b>@myvoyage.app</b> for geography trivia" },
};
