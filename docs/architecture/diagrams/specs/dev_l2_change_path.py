from svgkit import Board

d = Board("Development · Level 2 · The change path",
          "One issue, the skill's steps 1 to 8. Read the numbers in order; red cards send the run elsewhere.",
          col_headers=["Pick", "Propose", "Apply", "Review", "Learnings", "Archive", "Gate", "Merge",
                       "After merge"])
d.LANE_LABEL = 96
d.lane("GH", "browser", "GitHub", "n", "Repo and issues")
d.lane("W", "gear", "Agent worktree", "a", "Workstation build")
d.lane("G", "check", "Checks", "e", "Decisions in the skill")
d.lane("M", "operator", "Maintainer", "x", "Hand-off")
d.lane("CI", "workflow", "GitHub Actions", "d", "CI")

d.card("W", 0, "Pick an issue, cut a branch")
d.card("W", 1, "Propose the change")
d.card("W", 2, "Apply it, test-first")
d.card("W", 3, "Review, one round")
d.card("W", 4, "Write learnings")
d.card("W", 5, "Archive the change")
d.card("W", 6, "Gate: make check")
d.card("W", 7, "Squash merge")

d.card("GH", 0, "Labelled issue", number=False)
d.card("GH", 0, "Run on main's head", number=False)
d.card("GH", 6, "Pull request", number=False, color="a")
d.card("GH", 7, "main", number=False, color="a")
d.card("GH", 8, "Run result, read by the next pick", number=False)

d.card("W", 3, "Fix findings", number=False)
d.card("W", 6, "Gate file", number=False)

d.card("G", 0, "main failed: fix it first", number=False)
d.card("G", 1, "No ADR settles it: hand off", number=False)
d.card("G", 7, "Gate file not head and 0: rerun 7", number=False)
d.card("G", 7, "main moved: merge, rerun 7", number=False)
d.card("G", 7, "Ledger, custody, funds out: hold", number=False)

d.card("M", 1, "Relabelled, handed over", number=False)
d.card("M", 7, "Relabelled, held", number=False)

d.card("CI", 8, "check.yml: make check", number=False)
