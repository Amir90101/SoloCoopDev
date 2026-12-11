# Jira — project ONB

- `onboarding-jira-import.csv` — 34 issues: 6 epics (one per lab + final), stories, bugs and tasks, with sprints, story points, statuses and dates.
- `BOARD.md` — the board as it is in Jira, with the real keys.

Import (Jira Cloud, company-managed Scrum project with key **ONB**, empty):

1. Project settings → *System* → **External system import** → **CSV**, choose `onboarding-jira-import.csv`.
2. Map the columns: Issue Id → *Issue Id*, Parent → *Parent*, Issue Type, Summary, Description, Status, Priority, Labels, Sprint, Story Points, Created → *Date Created*, Resolved → *Date Resolved*.
3. Map statuses `To Do`, `In Progress`, `Done` to the board columns. The importer creates epics first (ONB-1…6), then the rest in file order.
4. Sprint names do not import (Jira wants sprint ids): create the six sprints on the board and move the issues in, as was done for board 35.

Dates come from the git history of each lab (commit dates on the lab branches). Jira's own history still shows the import date.
