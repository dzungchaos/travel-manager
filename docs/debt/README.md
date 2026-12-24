# Debt register

One file per problem that someone noticed and did not fix, because it was outside the change they
were making (AGENTS.md rule 9). Writing it down keeps the change small without losing the problem.

- **Add an item** in the pull/merge request where you noticed it: copy `TEMPLATE.md` to
  `YYYY-MM-DD-<topic>.md` and fill it in from what you saw (file and line, command output), not
  from guesses. One problem per file.
- **Fix an item** like any other change: its `Size` suggests the lane. The pull/merge request that
  fixes it deletes the file; git history keeps it.
- **Review the list** when you plan work. An item nobody will fix is deleted too, with the reason
  in the commit message.

`pipeline/check-design-docs.sh` checks that each item has the template's lines and sections.
