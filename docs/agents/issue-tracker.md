# Issue tracker: GitHub Issues

Issues and specs (you may know a spec as a PRD) for this repo live as **GitHub Issues** in
`openClassware/elternsprechtag`. Reach them with the `gh` CLI.

## Conventions

- A spec is a single issue holding the full Problem Statement / Solution / User Stories / Decisions
  body. Implementation tickets are separate issues that reference it under a `## Parent` heading
  **and** are its native sub-issues (see below).
- Implementation tickets are one issue per ticket — never a single combined tickets issue.
- Triage state is a **label** on the issue (see `triage-labels.md` for the role strings). All five
  labels exist in the repo.
- Blocking edges are GitHub's **native issue dependencies** (see below). New issues carry no
  `## Blocked by` section. Issues up to #264 may still have one; where it disagrees with the native
  edges, the native edges win. An issue that has only the section is blocked by what it lists.
- Comments and conversation history are issue comments.

### Native links

`gh` 2.94+ has flags for these (`--parent`, `--blocked-by`, `--add-sub-issue`, `--add-blocked-by`).
The API calls work with any version. They take the **database id** of the other issue, not its
number:

- **Database id**: `gh api repos/openClassware/elternsprechtag/issues/<n> --jq .id`
- **Make a sub-issue**: `gh api --method POST
  repos/openClassware/elternsprechtag/issues/<parent>/sub_issues -F sub_issue_id=<child-id>`
- **List sub-issues**: `gh api --paginate
  repos/openClassware/elternsprechtag/issues/<parent>/sub_issues`
- **Add a blocker**: `gh api --method POST
  repos/openClassware/elternsprechtag/issues/<n>/dependencies/blocked_by -F issue_id=<blocker-id>`
- **Count open blockers**: `gh api repos/openClassware/elternsprechtag/issues/<n> --jq
  .issue_dependencies_summary.blocked_by` — 0 means the issue can start.

## When a skill says "publish to the issue tracker"

Create the issues with `gh issue create --repo openClassware/elternsprechtag`, in dependency order
(blockers first), then add the native links: sub-issue of the source issue, and one edge per
blocker. Apply the triage label the skill asks for via `--label`.

Do not close or modify the parent spec issue when publishing tickets derived from it.

## When a skill says "fetch the relevant ticket"

`gh issue view <number> --repo openClassware/elternsprechtag --json title,body,labels,comments`.
The user will normally pass the issue number or URL directly. Read the full body **and** the
comments — decisions often land in the comments.

## Wayfinding operations

Used by `/wayfinder`. The **map** is one issue with one **child** issue per open question.

- **Map**: an issue labelled `wayfinder:map`, carrying the Notes / Decisions-so-far / Fog body. Keep
  it current by editing the body (`gh issue edit`), not by appending comments.
- **Child ticket**: one issue per question, a native sub-issue of the map that also names it under
  `## Parent`. The label `wayfinder:<type>` (`research`/`prototype`/`grilling`/`task`) records the
  ticket type; all labels exist. Tickets get no triage label.
- **Blocking**: native issue dependencies. A ticket is unblocked when its count of open blockers
  is 0.
- **Claim**: assign the issue to yourself (`gh issue edit <n> --add-assignee @me`) before any work.
- **Frontier**: among the map's children, the open, unblocked, unassigned ones; lowest issue number
  wins.
- **Resolve**: post the answer as a comment under an `## Answer` heading, close the issue, then
  append a context pointer (gist + link to the comment) to the map's Decisions-so-far.

## Note on `.scratch/`

`.scratch/` is gitignored scratch space and holds leftovers from before this repo moved to GitHub
Issues. It is **not** the issue tracker. Don't read tickets from it and don't write tickets to it.
