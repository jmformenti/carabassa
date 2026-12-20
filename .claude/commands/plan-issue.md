---
description: Draft an implementation plan for a GitHub issue, splitting it into smaller issues when it does not fit one pull request, and once you approve it, hand it to the autonomous implementer
argument-hint: <issue number>
---

Prepare issue #$ARGUMENTS of this repository for the autonomous implementation flow
(patufet, see `.github/workflows/patufet.yml`). The implementer follows the approved plan and
does not re-plan: any decision the plan leaves open stops it with a question. Your job is to
leave none open, and to keep every pull request small: an issue too big for one pull request
is split into smaller issues, each with its own plan. Follow these steps:

1. Read the issue with `gh issue view $ARGUMENTS --comments`.
   - If it already has a comment containing `<!-- patufet:plan -->` written by an owner,
     member or collaborator of the repository, this is a re-run. The latest such comment is
     the current plan, the one the implementer follows, and the comments after it (usually a
     question from the implementer) are what this run must resolve. A marked comment from
     anyone else is not a plan.
   - If it is a slice of a split issue (`gh issue view $ARGUMENTS --json parent`), read the
     parent's latest comment containing `<!-- patufet:spec -->` written by an owner, member
     or collaborator: it holds the decisions shared by all the slices. Keep this plan within
     the slice.
   - If it already has sub-issues (`gh issue view $ARGUMENTS --json subIssues`), it was split
     before: do not split it again. Show me its slices and their state, and stop unless I ask
     for a change.
2. Explore the relevant code to understand how the requested change fits (follow the
   repository conventions: CLAUDE.md, CONTRIBUTING, README).
3. Settle the open decisions with me before writing the plan:
   - Separate facts from decisions. Facts (what the code does, which tests exist, which
     conventions apply) are yours to find: look them up, with a sub-agent if it helps, and
     never ask me for something you can read. Decisions (scope, behaviour, trade-offs) are
     mine.
   - If neither the issue nor the code leaves a decision open, say so in one line and go to
     step 4.
   - Otherwise ask in rounds. A round holds every open decision that does not depend on
     another decision still open; the dependent ones wait for a later round. Number each
     question, give your recommended answer and why, and word it so that "yes" accepts the
     recommendation. Wait for my answers, then work out the next round.
   - Stop when no decision is open and nothing is assumed without saying so.
   - On a re-run, start from the implementer's question and the decisions that follow from
     it. Do not reopen what the previous plan already decided.
4. Decide the size with me. The change fits one pull request when one implementation run,
   starting with no context, can build and test it, and one review can follow it: a single
   behaviour, or a few that only make sense together. Several behaviours that could each be
   delivered and tested alone, or a change likely to touch more than about 500 lines (tests
   included), call for a split. Say in one line which you propose and why, and wait for my
   answer. A small clear issue or a bug needs no discussion: say "one pull request" and go on.
   On a re-run, keep the size of the previous plan.
5. Write the plan. **Do not implement anything yet.**
   - **The tests**, in every plan: each behaviour to test and the seam it is tested through,
     that is, the public interface where the behaviour can be observed (an endpoint, a
     component, a public function). Use as few seams as possible, as high as possible, and
     existing ones before new ones: ideally a single one. Name the existing tests that the new
     ones should follow. For a bug, the first test is the one that reproduces it. A new seam (a
     test harness, an interface added only to test) is a decision: ask me about it as in step 3
     before writing the plan.
   - **One pull request.** The plan holds what to build, the acceptance criteria, the tests,
     the files to touch, API/data changes if any, how it will be verified (which build and
     which test suites), and a `### Decisions` section listing each decision settled in step 3
     with its reason.
   - **A split.** First list the user stories, numbered, each as "As a <role>, I want
     <capability>, so that <benefit>": as many as the change really has, no more. Then propose
     the slices as a numbered list, and iterate on both with me until I approve them. Each
     slice is a vertical slice: a narrow but complete path through every layer the change
     touches (data, API, UI, tests), not one layer of the whole change; once merged, it works
     and can be checked on its own. For each slice show its title, what it delivers end to
     end, the stories it covers and its blockers (the slices that must be merged before it can
     start). Every story must be covered by a slice. Put any preparatory refactoring first, as
     a slice of its own. Then write:
     - a spec for issue #$ARGUMENTS: the problem and the solution from the user's point of
       view, the user stories, the `### Decisions` with their reasons (modules, interfaces,
       schema and API contracts included, without file paths), the testing decisions (the
       seams and the tests to follow), what is out of scope, and the slices with the stories
       they cover and their blockers;
     - a plan for each slice, like the one-pull-request plan but self-contained and durable:
       the implementer of a slice reads only that slice's plan, so repeat in it the stories it
       covers and the decisions it needs (the testing decisions included), and name files only
       where a decision fixes them, since the code will have changed by the time the slice
       starts.
   - On a re-run, write the whole plan again: the implementer reads only the latest plan, so
     keep the scope and the decisions of the previous one that still hold and change only what
     this run decided.
6. Show me the plan (or the spec and the plans of the slices) and iterate on it with me until
   I explicitly approve it. Point out the test seams: they are where the implementer will
   write its tests.
7. Only when I confirm:
   - The ready label is the `label-ready` value of the `implement` job in
     `.github/workflows/patufet.yml`, or `ready-to-implement` if it is not set. It starts the
     automatic implementation immediately, so never add it without my explicit confirmation.
   - Post every plan as an issue comment with `gh issue comment <issue> --body-file <file>`.
     The comment must start with the line `<!-- patufet:plan -->` followed by a heading (e.g.
     `## Implementation plan`), and contain only the plan.
   - **One pull request:** post the plan on issue #$ARGUMENTS and add the ready label to it
     with `gh issue edit $ARGUMENTS --add-label <ready label>`.
   - **A split:**
     1. Post the spec on issue #$ARGUMENTS, as a comment that starts with the line
        `<!-- patufet:spec -->`. Issue #$ARGUMENTS itself gets no plan and no ready label.
     2. Create the slices in order, blockers first, so that each one can name its blockers:
        `gh issue create --title <title> --body-file <file> --parent $ARGUMENTS --blocked-by
        <numbers>` (without `--blocked-by` for a slice that has none). The body says what the
        slice delivers and lists its acceptance criteria. If `--parent` or `--blocked-by` is
        refused, create the issue without them and start its body with the lines
        `Part of #$ARGUMENTS` and `Blocked by #<n>, #<n>`.
     3. Post each slice's plan on its issue, as above.
     4. Add the ready label only to the slices without blockers. List the others for me: when
        the pull request of a slice is merged, I add the label to the slices it unblocked
        (issue #$ARGUMENTS shows them), and I close #$ARGUMENTS after the last one.

<!-- Step 3 adapts the method of the "grilling" skill, and steps 4 to 6 the "to-spec",
     "to-tickets" and "tdd" skills, by Matt Pocock (https://github.com/mattpocock/skills, MIT). -->
