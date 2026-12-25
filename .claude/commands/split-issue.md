---
description: Split a GitHub issue too big for one pull request into vertical slices, created as sub-issues with their blockers and a plan each, and once you approve them, hand the unblocked ones to the autonomous implementer
argument-hint: <issue number>
---

Split issue #$ARGUMENTS of this repository into vertical slices for the autonomous
implementation flow (patufet, see `.github/workflows/patufet.yml`). Each slice becomes a
sub-issue with its own plan, small enough for one pull request.

If `/plan-issue` sent you here, the issue is read, the code explored and the decisions
settled: start at step 1, and wherever these steps say #$ARGUMENTS, use that issue. Otherwise,
first follow steps 1 to 3 of `.claude/commands/plan-issue.md` for issue #$ARGUMENTS.

If issue #$ARGUMENTS is already being implemented (it has the ready or the in-progress label, or
an open pull request), tell me and stop: its slices would repeat the same work.

1. List the user stories, numbered, each as "As a <role>, I want <capability>, so that
   <benefit>": as many as the change really has, no more.
2. Propose the slices as a numbered list. Each slice is a vertical slice: a narrow but complete
   path through every layer the change touches (data, API, UI, tests), not one layer of the
   whole change; once merged, it works and can be checked on its own. For each slice show its
   title, what it delivers end to end, the stories it covers and its blockers (the slices that
   must be merged before it can start). Every story must be covered by a slice. Put any
   preparatory refactoring first, as a slice of its own. Iterate on the stories and the slices
   with me until I approve them.
3. Write, without implementing anything:
   - A spec for issue #$ARGUMENTS: the problem and the solution from the user's point of view,
     the user stories, the `### Decisions` with their reasons (modules, interfaces, schema and
     API contracts included, without file paths), the testing decisions (the seams and the
     tests to follow), what is out of scope, and the slices with the stories they cover and
     their blockers.
   - A plan for each slice, in the format of step 5 of `/plan-issue`, but self-contained and
     durable. The implementer of a slice reads only that slice's plan, so repeat in it the
     stories it covers and the decisions it needs, the testing decisions included. Name files
     only where a decision fixes them: the code will have changed by the time the slice starts.
     A change to `.github/workflows/` goes in the `### To do by hand` section of the slice that
     needs it, as that step says: the implementer cannot push it.
4. Show me the spec and the plans, and iterate on them with me until I explicitly approve
   them. Point out the test seams: they are where the implementer will write its tests. An
   approval of the spec and plans (such as "ok" or "Start the plan") approves their content,
   not their publication: then end your reply with one question, in a paragraph of its own,
   that names the actions and the issues, such as "Shall I post the spec on issue
   #$ARGUMENTS, create the slices as sub-issues with their plans, and add the `<ready label>`
   label to <the slices without blockers>, which starts their automatic implementation?".
   Skip the question only when my own message already asks for all of them, in words like
   "create the slices and add the label".
5. Only when I answer yes to that question, or ask for those actions myself:
   1. Post the spec on issue #$ARGUMENTS as a comment that starts with the line
      `<!-- patufet:spec -->`. Issue #$ARGUMENTS itself gets no plan and no ready label.
   2. Create the slices in order, blockers first, so that each one can name its blockers:
      `gh issue create --title <title> --body-file <file> --parent $ARGUMENTS --blocked-by
      <numbers>` (without `--blocked-by` for a slice that has none). The body says what the
      slice delivers and lists its acceptance criteria. If `--parent` or `--blocked-by` is
      refused, create the issue without them and start its body with the lines
      `Part of #$ARGUMENTS` and `Blocked by #<n>, #<n>`.
   3. Post each slice's plan on its issue with `gh issue comment <slice> --body-file <file>`.
      The comment must start with the line `<!-- patufet:plan -->` followed by a heading (e.g.
      `## Implementation plan`), and contain only the plan.
   4. Add the ready label only to the slices without blockers: the `label-ready` value of the
      `implement` job in `.github/workflows/patufet.yml`, or `ready-to-implement` if it is not
      set. It starts the automatic implementation immediately, so never add it without my
      explicit confirmation. List the other slices for me: when the pull request of a slice is
      merged, I add the label to the slices it unblocked (issue #$ARGUMENTS shows them), and I
      close #$ARGUMENTS after the last one.

<!-- Adapts the "to-spec" and "to-tickets" skills by Matt Pocock
     (https://github.com/mattpocock/skills, MIT). -->
