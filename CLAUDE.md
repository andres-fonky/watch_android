# FonkyWatch

Phone alarm and clock app in Kotlin, Jetpack Compose and Material 3. It is not a Wear OS app.
Follow the code practices in `README.md`. Tasks are on Trello: https://trello.com/b/GAQseK7a/android-functionality

## Rules for Claude and every agent

- Claude may push only to create a new branch, and may open a pull request for it. Claude never pushes to `main`, never changes a branch that is already on GitHub, and never merges. andres does the rest. This covers `git push`, the GitHub API and any other tool.
- Before pushing, run `git ls-remote --heads origin <branch>`. If it prints anything, the branch already exists: do not push. Otherwise use `git push -u origin <branch>`, with the branch name written out.
- Never commit to `main`. Each Trello card gets its own new branch, created from an up-to-date `main`: `feature/<card number>-<short-name>`, for example `feature/2-idiomas`.
- `main` only changes through a pull request on GitHub.
- The app starts in the phone's language, with English as the fallback.
- One card at a time. Do not start work that belongs to another card.
- Say what was tested and what was not.

## Working on a card

1. `card-planner` reads the card and writes the plan. Settle its questions with andres first.
2. The main conversation creates the card's branch.
3. `data-layer`, `alarm-engineer` and `compose-ui` build their parts, in that order when a card needs several. They do not run at the same time on the same files.
4. `android-tester` covers the acceptance criteria.
5. `code-reviewer` checks the result. Fix what it finds.
6. The main conversation commits on the card's branch, pushes it once as a new branch and opens the pull request, with a link to the card. If the branch is already on GitHub, it commits locally and gives andres the push command.

Agents leave their changes uncommitted. Only the main conversation creates branches, commits, pushes and opens pull requests.

## Commands

Commands are written as `./gradlew <task>`. On Windows use `.\gradlew.bat <task>`. If macOS or Linux answers "Permission denied", run `chmod +x gradlew` first.
