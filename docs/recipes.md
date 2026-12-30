# Recipes that are told

A new recipe opens a talk, by voice or by typing. The form is one touch away.

**How a turn works.** `core/RecipeTeller.kt` reads what was said with written rules, without the AI download: ingredients, amounts, corrections ("no, 2 onions", "make it half", "remove the salt"), the name, how many it feeds, the cooked weight and the steps. It returns what changed (`Did`) and the one thing to ask next (`Want`). `app/ui/RecipeTalk.kt` says that back and draws the pot. Nothing is saved before a clear yes to the whole recipe read back.

**Amounts.** An amount the person said is taken as it is. "A handful", "a little", "to taste" and "oil for frying" get a usual amount, are marked with ≈ and can be changed by touch. Salt to taste and frying oil grow with the pot. Everything that counts and has no amount is asked for.

**Unknown words** are asked, never guessed: a similar ingredient to touch, the list, or leaving it out. What the person picks is remembered. Where the AI is downloaded it may name one ingredient of the list as a suggestion; it cannot add anything or set an amount. This suggestion has not been tried with the real model yet.

**One thing, many names.** Names come from the food list (`Foods.forCooking()`, `Foods.choices()`), then by sound without the gaps ("murunga kai", "coco nut oil"), then one letter away when the words mean nothing by themselves; what was only taken for a name is said back ("I took “X” for Y"). The same thing under a second name joins the first, and is corrected or taken out by any of its names. Things that only share a word (coconut, coconut milk) never join.

**Two meanings.** "Coriander", "mango", "chilli" and the like: the amount and the pot decide (a teaspoon of coriander is the seed), and "I meant ..." offers the other in one touch. It is offered only for words that are truly double or where the choice changes the energy.

**Finished dishes** ("sambar" in a recipe) are asked about once. A cooked weight ("200 g cooked rice") takes the cooked food; where the list has only the raw one, 37 % of the weight is taken as dry and marked as a guess.

**Questions in between** ("how much protein is in urad dal?") are answered from the list, and the talk goes on where it was.

**The search while cooking** shows ingredients only (`Food.isIngredient()`), with "Search all foods" as the way out.

**Leaving** the page or closing the app keeps the pot until the recipe is saved. A second recipe with the same name is asked about: keep both, or replace. Undo goes back twelve turns, also after "Start over".

## Tests

Two sets of told recipes in English, Tamil and Tamil in English letters were written before the rules they judge: `told-recipes.txt` before there were any rules, `told-recipes-2.txt` after the first set had been scored and before anything was changed. A case counts only when every ingredient, amount and answer is right.

| Set | First run, before any fix | After looking at the misses |
|---|---|---|
| told-recipes.txt, 67 cases | 65 | 67 |
| told-recipes-2.txt, 30 cases | 24 | 30 |

| told-names.txt, 157 names | 136 | 157 |
| told-recipes-3.txt, 37 recipes | 29 | 37 |
| told-fresh.txt, 50 cases, written after the rules were fitted to the others | 44 | see below |

The first column is the honest one for a recipe nobody has tried yet, and 44 of 50 is the one for the present rules. Of its six misses two were expectations that were too strict; "no, it is moong dal" and two Tamil spellings were real and are fixed; chocolate milk goes in without a question. After the first run, three expected names were changed because the food list got new foods (whole dry chillies, ginger garlic paste). When the food list grew again, five names and one recipe got a second accepted food.

`RecipeTest` runs the whole talk on a virtual phone. Speech itself is not part of it: a virtual phone has no voice to listen to.
