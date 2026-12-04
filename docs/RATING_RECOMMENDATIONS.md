# Rating recommendations

FluentMai uses the local B50 and the same DX Rating formula as the single-song calculator.
The official constant determines the B50 ranking and the estimated gain. The Diving Fish fitted
constant determines the fitted Rating at a given achievement.

- **Version range.** B35 uses earlier major versions. B15 uses the current major version. An
  eligible target must exceed the lowest official Rating in the selected group. Its fitted
  Rating must be at most three points above the highest fitted Rating in the entire B50,
  evaluated at each existing score's achievement.
- **Priority.** Efficiency sorts by official constant minus fitted constant, highest first.
  Success rate sorts by the target's fitted Rating, lowest first. Ties favor the larger
  estimated gain and then the lower target achievement.
- **Target grades.** SSS+ uses 100.5000%, SSS uses 100.0000%, and SSS 以下 uses half-point
  increments below 100.0000%. The default is B35, efficiency, and all three target grades on.

The page displays up to three distinct charts. Each result shows the target grade, its exact
achievement, and the estimated gain, calculated as the target's official Rating minus the
selected group's lowest official Rating. Targets already reached on a chart are excluded.

If some B50 entries lack fitted data, the page displays coverage and uses the highest fitted
Rating among the entries with available data. An empty selected group or B50 with no fitted
data cannot supply a recommendation baseline.
