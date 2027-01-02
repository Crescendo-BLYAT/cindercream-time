\# Station Recipes



This folder holds JSON recipe files used by `pc/brew\_recipe.py` to generate instrumental tracks with ACE-Step 1.5.



To keep custom prompts private, all `\*.json` files in this folder (along with `\*.meta.json` sidecars and `seeds.log`) are gitignored by default. Only `README.md` and `station\_template.json.example` are tracked.



\## Quick Start



1\. Copy `station\_template.json.example` and rename it to `<your\_station>.json` (for example, `my\_custom\_station.json`).

&#x20;  \*(Keeping the `.example` extension prevents the template from showing up in `--list`.)\*

2\. Edit the fields to match your desired genre, instruments, tempo, and mood.

3\. Verify your recipe is detected and inspect its resolved settings:



&#x20;  ```bash

&#x20;  python pc/brew\_recipe.py --list

&#x20;  python pc/brew\_recipe.py my\_custom\_station --show

