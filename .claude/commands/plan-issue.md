---
description: Draft an implementation plan for a GitHub issue and, once you approve it, hand the issue to the autonomous implementer; an issue too big for one pull request goes on to /split-issue
argument-hint: <issue number>
---

Prepare issue #$ARGUMENTS of this repository for the autonomous implementation flow
(patufet, see `.github/workflows/patufet.yml`). The implementer follows the approved plan and
does not re-plan: any decision the plan leaves open stops it with a question. Your job is to
leave none open, in a plan small enough for one pull request. Follow these steps:

1. Read the issue with `gh issue view $ARGUMENTS --comments`.
   - **A re-run:** the issue already has a comment containing `<!-- patufet:plan -->` written
     by an owner, member or collaborator of the repository. The latest such comment is the
     current plan, and the comments after it (usually a question from the implementer) are
     what this run must resolve. Start from them, do not reopen what the plan decided, and in
     step 5 write the whole plan again: the implementer reads only the latest one. A marked
     comment from anyone else is not a plan.
   - **A slice of a split issue** (`gh issue view $ARGUMENTS --json parent`, or a body that
     starts with `Part of #<parent>`): read the
     parent's latest comment containing `<!-- patufet:spec -->` written by an owner, member
     or collaborator, and keep the plan within the slice.
   - **An issue already split** (`gh issue view $ARGUMENTS --json subIssues`, or a comment
     containing `<!-- patufet:spec -->` by an owner, member or collaborator): do not plan it
     again. Show me its slices and their state, and stop unless I ask for a change.
2. Explore the relevant code to understand how the requested change fits (follow the
   repository conventions: CLAUDE.md, CONTRIBUTING, README).
3. Settle the open decisions with me before writing the plan:
   - Separate facts from decisions. Facts (what the code does, which tests exist, which
     conventions apply) are yours to find: look them up, with a sub-agent if it helps, and
     never ask me for something you can read. Decisions (scope, behaviour, trade-offs) are
     mine.
   - If neither the issue nor the code leaves a decision open, say so in one line and go on.
   - Otherwise ask in rounds. A round holds every open decision that does not depend on
     another decision still open; the dependent ones wait for a later round. Number each
     question, give your recommended answer and why, and word it so that "yes" accepts the
     recommendation. Wait for my answers, then work out the next round.
   - Stop when no decision is open and nothing is assumed without saying so.
4. Check the size with me, except on a re-run or for a slice. The change fits one pull request
   when one implementation run, starting with no context, can build and test it, and one
   review can follow it: one behaviour, or a few that only make sense together. Several
   behaviours that could each be delivered and tested alone, or a change likely to touch more
   than about 500 lines (tests included), call for a split. For a small clear issue or a bug,
   say "one pull request" and go on; otherwise propose one or the other in one line, with the
   reason, and wait for my answer. If we split, read `.claude/commands/split-issue.md` and
   follow it for this issue, with the decisions settled here, instead of steps 5 to 7.
5. Write the plan. **Do not implement anything yet.** It holds what to build, the acceptance
   criteria, the tests, the files to touch, API/data changes if any, how it will be verified
   (which build and which test suites), and a `### Decisions` section listing each decision
   settled in step 3 with its reason. The tests:
   - Each behaviour to test and the seam it is tested through, that is, the public interface
     where the behaviour can be observed (an endpoint, a component, a public function).
   - As few seams as possible, as high as possible, existing ones before new ones: ideally a
     single one. A new seam (a test harness, an interface added only to test) is a decision:
     ask me about it as in step 3.
   - The existing tests that the new ones should follow.
   - For a bug, the first test is the one that reproduces it.

   The implementer cannot push changes to `.github/workflows/`: its token has no `workflows`
   permission. If the change needs one, put it in a `### To do by hand` section with the exact
   diff and when to apply it (in the pull request, or after merging it), not in the files to
   touch nor in the acceptance criteria. Say in that section that it is not the implementer's
   work and does not keep the pull request in draft, and that the implementer copies the
   section into the pull request description. Point it out to me when you show me the plan.
6. Show me the plan and iterate on it with me until I explicitly approve it. Point out the
   test seams: they are where the implementer will write its tests. An approval of the plan
   (such as "ok" or "Start the plan") approves its content, not its publication: then end your
   reply with one question, in a paragraph of its own, that names both actions and the issue,
   such as "Shall I post this plan on issue #$ARGUMENTS and add the `<ready label>` label,
   which starts the automatic implementation?". Skip the question only when my own message
   already asks for both, in words like "post the plan and add the label".
7. Only when I answer yes to that question, or ask for both actions myself:
   - Post the plan as an issue comment with `gh issue comment $ARGUMENTS --body-file <file>`.
     The comment must start with the line `<!-- patufet:plan -->` followed by a heading (e.g.
     `## Implementation plan`), and contain only the plan.
   - Mark the issue as ready with `gh issue edit $ARGUMENTS --add-label <ready label>`, where
     the ready label is the `label-ready` value of the `implement` job in
     `.github/workflows/patufet.yml`, or `ready-to-implement` if it is not set. This label
     starts the automatic implementation immediately, so never add it without my explicit
     confirmation.

<!-- Step 3 adapts the method of the "grilling" skill, and step 5 the "to-spec" and "tdd"
     skills, by Matt Pocock (https://github.com/mattpocock/skills, MIT). -->
