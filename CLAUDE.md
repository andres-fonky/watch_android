# FonkyWatch

Phone alarm and clock app in Kotlin, Jetpack Compose and Material 3. It is not a Wear OS app.
Follow the code practices in `README.md`. Tasks are on Trello: https://trello.com/b/GAQseK7a/android-functionality

## Rules for Claude and every agent

- Claude may always push to any branch except `main`, new or already on GitHub, and may open pull requests. Claude never pushes to `main` and never merges a pull request. andres does that. This covers `git push`, the GitHub API and any other tool.
- Push with `git push -u origin <branch>`, with the branch name written out. `.claude/settings.json` blocks a push without a branch name, force pushes and deleting branches.
- Before starting any task, update the Trello board as described in "Before starting a task".
- Never commit to `main`. Each Trello card gets its own new branch, created from an up-to-date `main`: `feature/<card number>-<short-name>`, for example `feature/2-idiomas`.
- `main` only changes through a pull request on GitHub.
- The app starts in the phone's language, with English as the fallback.
- One card at a time. Do not start work that belongs to another card.
- Say what was tested and what was not.

## Before starting a task

The main conversation does this, before any other work:

1. Move the task's Trello card to "En proceso".
2. Check every other card in "En proceso". If its pull request is merged on GitHub, move the card to "Hecho". If the pull request is open, was closed without merging or does not exist, leave the card where it is.

If there are no Trello tools, tell andres which cards to move.

## Working on a card

1. `card-planner` reads the card and writes the plan. Settle its questions with andres first.
2. The main conversation creates the card's branch.
3. `data-layer`, `alarm-engineer` and `compose-ui` build their parts, in that order when a card needs several. They do not run at the same time on the same files.
4. `android-tester` covers the acceptance criteria.
5. `code-reviewer` checks the result. Fix what it finds.
6. The main conversation commits on the card's branch, pushes it and opens the pull request, with a link to the card. Later fixes are pushed to the same branch while its pull request is open.

Agents leave their changes uncommitted. Only the main conversation moves Trello cards, creates branches, commits, pushes and opens pull requests.

## Commands

Commands are written as `./gradlew <task>`. On Windows use `.\gradlew.bat <task>`. If macOS or Linux answers "Permission denied", run `chmod +x gradlew` first.
