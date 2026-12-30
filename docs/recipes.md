# Recipes that are told

A new recipe opens a talk, by voice or by typing. The form is one touch away.

**How a turn works.** `core/RecipeTeller.kt` reads what was said with written rules, without the AI download: ingredients, amounts, corrections ("no, 2 onions", "make it half", "remove the salt"), the name, how many it feeds, the cooked weight and the steps. It returns what changed (`Did`) and the one thing to ask next (`Want`). `app/ui/RecipeTalk.kt` says that back and draws the pot. Nothing is saved before a clear yes to the whole recipe read back.

**Amounts.** An amount the person said is taken as it is. "A handful", "a little", "to taste" and "oil for frying" get a usual amount, are marked with ≈ and can be changed by touch. Salt to taste and frying oil grow with the pot. Everything that counts and has no amount is asked for.

**Unknown words** are asked, never guessed: a similar ingredient to touch, the list, or leaving it out. What the person picks is remembered. Where the AI is downloaded it may name one ingredient of the list as a suggestion; it cannot add anything or set an amount. This suggestion has not been tried with the real model yet.

**The search while cooking** shows ingredients only (`Food.isIngredient()`), with "Search all foods" as the way out.

**Leaving** the page keeps the pot until the app is closed by the system or the recipe is saved. Undo goes back twelve turns, also after "Start over".

## Tests

Two sets of told recipes in English, Tamil and Tamil in English letters were written before the rules they judge: `told-recipes.txt` before there were any rules, `told-recipes-2.txt` after the first set had been scored and before anything was changed. A case counts only when every ingredient, amount and answer is right.

| Set | First run, before any fix | After looking at the misses |
|---|---|---|
| told-recipes.txt, 67 cases | 65 | 67 |
| told-recipes-2.txt, 30 cases | 24 | 30 |

The first column is the honest one for a recipe nobody has tried yet. After the first run, three expected names were changed because the food list got new foods (whole dry chillies, ginger garlic paste). There is no third set, so how the present rules do on new recipes is not measured.

`RecipeTest` runs the whole talk on a virtual phone. Speech itself is not part of it: a virtual phone has no voice to listen to.
