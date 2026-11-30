# Repository statistics

This branch holds no code and is never merged. It keeps the repository's traffic, which GitHub
holds for 14 days only, and the download counts of each release's files. The workflow
`.github/workflows/stats.yml` on `master` appends to it once a day; nothing else writes here.

Dates are UTC.

- `views.csv`: page views and unique visitors per day. Each run fetches the last 14 days and
  replaces each day's row with the newest count, since GitHub's count for a day can still grow.
- `clones.csv`: clones and unique cloners per day, kept the same way.
- `referrers.csv`: the sites that sent visitors, as GitHub totals them over the 14 days before
  each fetch date, one snapshot a day.
- `paths.csv`: the most viewed pages, totalled the same way.
- `downloads.csv`: each release file's downloads since its release, as of each fetch date.
