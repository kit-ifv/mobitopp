# Location Generation

The long-term model (population synthesis) generates **specific locations** inside the zones: one home location per
household and **opportunities** (workplaces, schools, shops, ...) per purpose. 
They are written to `location.csv`,
which the short-term model (demand simulation) reads, so households, fixed destinations and simulated activities refer
to the same locations by id.

Everything is set up in one YAML file, the *location generation config*. A complete example with all options is
`src/main/resources/location-generation-example.yaml` of the framework.

## Location ids

A location id (`LocationId`) is a `Long` that consists of two parts: the id of the zone a location is contained by, and a globally unique location id counter.
Internally, zone id, and global counter value are packed into a single `Long` value (by bit-shifting the zone id) to form the location id: `id = zoneId << 26 | localId`.


| part | bits | meaning |
|---|---|---|
| zone id | upper 38 | `ZoneId` of the zone the location lies in, `id ushr 26` |
| local id | lower 26 | number of the location inside the zone, `id and (2^26 - 1)` |

The local id `0` is the **zone centroid**: `LocationId.create(zoneId)` is the location of the zone itself. Zone-level
models (e.g. a destination choice over zones) select these centroid locations; the opportunity steps below replace
them by specific locations.

New location ids (and therefore new locations) can only be created inside a `LocationId.withNewLocations { ... }` scope (used by location generation steps). Ids read from
files are registered with `LocationId.advancePast`, so new ids never collide with loaded ones.

## The location generation config file

```yaml
global:           # input data and settings shared by all purposes
  ...
homeLocations:    # one location per household (purpose HOME)
  ...
opportunities:    # locations generated in advance, per purpose
  WORK: ...
  SHOPPING: ...
```

Purpose names are activity type names of the project, decoded by the `purposeOf` function passed to
`createLocationService` (e.g. `TutorialActivity::valueOf`). The config is validated before anything is read; all
errors (missing files, unknown options, contradicting settings) are reported together.

### The `global` section

The `global` section of the config defines the main datasources to be used for location generation, including road network, zone and land-use polygons and zone attractivity.
Some of the settings in `global` are defined as defaults for all purposes specified in the config, unless the purpose-specific config overwrites it with its own settings/data sources.

| key | meaning |
|---|---|
| `srid` | metric CRS (EPSG code) of all geometric calculations, e.g. `25832` (ETRS89 / UTM 32N). |
| `zones` | zone polygons. A Visum net file (`.net`, also compressed e.g. `.net.bz2`): zones matched by visum id, or by zone id if the zone has none. Or a GeoJSON/GeoPackage as object: `file`, `idProperty` (property with the zone id), optional `srid`, `layer` (GeoPackage table). |
| `visumLocale` | optional column names that differ from the mobiToppIO defaults, per table `connector`, `node`, `link`, `zone`, `polyZone`, e.g. `connector: { travelTimeCar: "T0_TSYS(P)" }`. |
| `landUse`* | land-use polygons with their type: `file`, `typeProperty`; GeoJSON, GeoPackage (`layer`) or the territories of a Visum net file (table `Gebiete`, `typeProperty` is one of its columns, e.g. `CODE_LC`). |
| `landUseWeights`* | weight of each land-use type per purpose: `file` (CSV), `purposeColumn` (rows filtered by the purpose name, or by `label`), `typeColumn` (default `landUseType`), `weightColumn` (default `weight`); or inline `weights: { "12100": 1.0 }`. |
| `network` | road network for road access: `file` (defaults to the zone file if that is a Visum net), `srid`, `roadAccess` (see below). |
| `maxLateralDistance` | maximum random distance in m beside the road for `addLateralDistance` (default 10). |
| `buildings`* | default building footprints for the building algorithms: `file`, `typeProperty` (e.g. the OSM `building` tag). |
| `keepDrawnBuildings`* | `true` (default): a building can receive any number of locations; `false`: at most one. |
| `keepDrawnBuildingsByType` | the same per building type, e.g. `house: false`. |
| `attractivity` | CSV of the zone attractivities (`;` separated, decimal comma allowed): column `zoneId` and one column `Attractivity:<Purpose>` per purpose, the activity type description with capitalized parts, e.g. `Attractivity:Work`, `Attractivity:Shopping_Daily`. Required by `numberOfLocations` `ATTRACTIVITY_UNIFORM` and `ATTRACTIVITY_SCALED_LOGNORMAL`. A missing column gives every zone attractivity 1 (with a warning). |

\* can be overwritten per purpose: `landUse` and `landUseWeights` by the purpose's own `landUse` / `landUseWeights`, `buildings` by `location.buildings` of the `BUILDINGS` and `BUILDINGS_BY_TYPE` placements, `keepDrawnBuildings` by `location.keepDrawnBuildings` of the `BUILDINGS` placement (`BUILDINGS_BY_TYPE` always uses the global settings per type). A purpose with `sameAs` takes them from the referenced purpose.

The config option `network.roadAccess` decides which link a location is connected to and can be specified by the following parameters:

| `by` | link |
|---|---|
| `NEAREST_MIDPOINT` | the link with the closest midpoint |
| `NEAREST_LINK` (default) | the closest link of the whole network |
| `NEAREST_LINK_IN_ZONE` | the closest link of the location's zone; `linkSelection`: `CONTAINED`, `TOUCHING` (default) or `MIN_LENGTH_IN_ZONE` (with `minLengthInZone` in m); `roadPosition`: `NEAREST_ON_LINK` (default) or `WITHIN_ZONE` |

### The Purposes sections: `homeLocations` and `opportunities.<PURPOSE>`

After defining default data sources and settings in the `global` section, purpose-specific location generation details can be configured.
We differentiate home locations from other purpose/activity locations, since home locations are created for every household produced by the population synthesis, while opportunities (activity locations with an attractivity weight) require a model to define the number of opportunities per zone. 

Other than determining the number of opportunities, location generation includes specifying an algorithm to generate a coordinate, as well as whether and how a road access should be computed.
A road access represents a point in the road network where agents would enter or exit the street when traveling from/to a location. Road access is defined by a link id (id of the road segment), and a relative position (value in `[0,1]`) along the links length.

| key | meaning |
|---|---|
| `location.by` | coordinate sampling / placement inside the zone, see below. |
| `nearestRoadAccess` | `false` (default): no road access; `true`: road access to the matched link, the location keeps its coordinate; or an object with `snapToRoad` (the location is moved onto the road) and `addLateralDistance` (then moved beside the road by a random distance up to `global.maxLateralDistance`, requires `snapToRoad`). |
| `landUse`, `landUseWeights` | own land use / weights instead of the global ones. |
| `numberOfLocations` | opportunities only, how many locations per zone (see below). |
| `sameAs` | opportunities only: share the location generation (placement, weights, road access, land use, building pools) of a purpose defined before; then `location`, `nearestRoadAccess`, `landUse` and `landUseWeights` must not be set. `numberOfLocations` stays its own. |

#### Number of opportunities per zone (`numberOfLocations.by`):

| `by` | number |
|---|---|
| `ATTRACTIVITY_UNIFORM` | zone attractivity of the purpose / `averageSize` (attractivity per location, default 1), rounded, at least one in zones with attractivity, none in zones without. `ATTRACTIVITY` is the old name and still accepted. |
| `ATTRACTIVITY_SCALED_LOGNORMAL` | the same number as `ATTRACTIVITY_UNIFORM`, but the opportunities of a zone get different attractivities, see below; parameters `averageSize` (default 1) and `stdDeviation` (default 0.25) |
| `CONSTANT` | `perZone` in every zone |
| `CSV` | from `file` with `zoneColumn` (default `zoneId`) and `countColumn` (default `count`); zones not listed get none |

#### Attractivity (size) of the opportunities

Every opportunity has an attractivity. It weights the opportunities of a zone when a zone is replaced by an
opportunity: in the long-term model for the fixed destinations (`assignOpportunities`), in the short-term model for the
destination choice (`addOpportunityChoice`). The attractivity does not change which zones are chosen, only which
opportunity of the chosen zone.

* `ATTRACTIVITY_UNIFORM`: the opportunities of a zone share its attractivity equally, each gets
  `zone attractivity / number of opportunities`.
* `ATTRACTIVITY_SCALED_LOGNORMAL`: each opportunity draws a size `exp(stdDeviation × N(0, 1))` from a log-normal
  distribution. The sizes are then scaled so that they sum up to the zone attractivity; the attractivities stay real
  numbers (not rounded), so every opportunity keeps a positive attractivity. This gives a few large and many small
  opportunities, like a few large employers or shopping centers among many small ones.
  * `stdDeviation` is the standard deviation of the logarithm of the sizes. About two thirds of the sizes lie within
    `exp(±stdDeviation)` times their median: within ×0.78 and ×1.28 for `0.25`, ×0.61 and ×1.65 for `0.5`, and
    ×0.37 and ×2.72 for `1.0`. `0` gives every opportunity the same attractivity, as `ATTRACTIVITY_UNIFORM`.
    Negative values are rejected.
  * A zone with a single opportunity gives it the whole zone attractivity.
  * Random numbers: per zone and purpose, one number of the zone's random generator (`zoneRandom`) seeds the
    generator of the sizes, also for zones with one or no opportunity. The sizes are reproducible with the same seed,
    and changing the attractivities does not shift the random numbers of other purposes or zones.
* `CONSTANT` and `CSV`: every opportunity has attractivity 1.

```yaml
opportunities:
  WORK:
    numberOfLocations:
      by: ATTRACTIVITY_SCALED_LOGNORMAL
      averageSize: 200      # number of locations = zone attractivity / 200
      stdDeviation: 0.5     # sizes vary by about ×0.6 to ×1.65 around their median
    location: { by: AROUND_CENTROID, radius: 150 }
```

`averageSize` must be positive. `stdDeviation` is only allowed with `ATTRACTIVITY_SCALED_LOGNORMAL`.


#### Placement / coordinate sampling (`location.by`):

| `by` | placement |
|---|---|
| `AROUND_CENTROID` | a random point within `radius` m (default 100) around the zone centroid, ignoring land use |
| `RANDOM_IN_LAND_USE` | a land-use area of the zone drawn by weight (see below), then a uniform random point in it |
| `BUILDINGS` | a building inside the drawn land-use area, the location is its centroid; optional `buildings`, `keepDrawnBuildings` |
| `BUILDINGS_BY_TYPE` | like `BUILDINGS`, but only `buildingTypes` (comma separated, all if not set); keeping drawn buildings is set per type globally |

The land-use placements draw the land-use area by `area × weight(purpose, landUseType)`; if no area of the zone has a
positive weight, by area only, and if the zone has no land use at all, the whole zone is used.

### Example

The example net has zone polygons and the road network, but no land use, so the locations are placed around the zone
centroids and connected to the nearest road of their zone:

```yaml
global:
  srid: 25832
  zones: data/network/rastatt.net.bz2   # zone polygons and road network
  network:
    roadAccess:
      by: NEAREST_LINK_IN_ZONE
      linkSelection: TOUCHING
  attractivity: data/zone-repository/attractivities.csv

homeLocations:
  location:
    by: AROUND_CENTROID
    radius: 150
  nearestRoadAccess:
    snapToRoad: true
    addLateralDistance: true

opportunities:
  WORK:
    numberOfLocations: { by: ATTRACTIVITY_UNIFORM, averageSize: 200 }
    location: { by: AROUND_CENTROID, radius: 150 }
    nearestRoadAccess: { snapToRoad: true }
  SHOPPING_DAILY:
    numberOfLocations: { by: ATTRACTIVITY_UNIFORM, averageSize: 300 }
    sameAs: WORK
```

## Use in the long-term model

```kotlin
PopulationSynthesis(...).execute {
    // 1. the location service of the config; input files are read on first use, each once
    val config = LocationGenerationConfig.read(Path("location-generation.yaml"))
    val locations = config.createLocationService(
        zones = zones,                          // Zone<Z> with Z : HasRegionType
        purposeOf = TutorialActivity::valueOf,  // purpose names of the config -> activity types
        repository = locationRepository,        // the generated locations are added here
        zoneRandom = randomProvider::provideFor // one random generator per zone, reproducible
    )
    // 2. all opportunities, before the fixed destinations
    val opportunities = generateOpportunities(locations)   // LocationIndex of opportunities and centroids
    // 3. candidate zones of the fixed destinations: the zones with opportunities of the purpose
    val workPlaces = opportunities.centroidsOfZonesWith(TutorialActivity.WORK).map { it.id }

    synthesize(...) {
        ...
        assignHouseholdLocations(TutorialActivity.HOME, locations)  // one home location per household
        ...
        assignFixedDestinations { work { ... potentialLocations = workPlaces ... } }  // chooses zones (centroids)
    }
    // 4. replace each chosen zone by an opportunity of the purpose in it, drawn by attractivity
    assignOpportunities(opportunities)

    writeStandardOutputCSV(...)                                     // includes location.csv
}
```

* `generateOpportunities` generates the opportunities of all purposes of `opportunities` and returns a
  `LocationIndex` (opportunities by purpose and zone, plus the zone centroids).
* `assignHouseholdLocations(purpose, locations)` generates one location per household of a zone and stores its id in
  the household (`household.attributes.location`).
* The fixed destination locators (`MetricBasedClosestLocation`, `CommunityBasedGroupLocator`,
  `MetricBandwidthLocator`, ...) work on zones. Give them the centroids of the zones with opportunities
  (`centroidsOfZonesWith`); otherwise `assignOpportunities` fails for a zone without opportunity of the purpose.
* `assignOpportunities` replaces every fixed destination that is a zone centroid by an opportunity of its purpose in
  that zone, weighted by attractivity, with the random generator of the person. Specific locations are kept.

## Output data format

`location.csv` (semicolon separated) contains all locations of the location repository: zone centroids, home
locations and opportunities.

| column | type | meaning |
|---|---|---|
| `id` | Long | location id (zone id and local id, see above) |
| `x` | Double | longitude, WGS84 |
| `y` | Double | latitude, WGS84 |
| `road_id` | Long | id of the link the location is connected to. A negative id is the opposite direction of the Visum link; `-9223372036854775808` (`Long.MIN_VALUE`) means no road access (e.g. zone centroids, purposes without `nearestRoadAccess`) |
| `road_pos` | Double | position on the link as share of its length, `[0, 1]` |
| `purpose` | Int | code of the activity type of an opportunity, empty for other locations |
| `attractivity` | Double | attractivity of an opportunity, empty for other locations |

```
id;x;y;road_id;road_pos;purpose;attractivity
410236485632;8.203092575073242;48.85721969604492;-9223372036854775808;0.5;;
410236485633;8.20126227183112;48.85790459526648;25211;0.5022592064971209;1;198.32571428571427
```

The other output files reference the locations by id:

| file | column | content |
|---|---|---|
| `household.csv` (legacy) | `homeLocation` | location id of the home (`homeX`/`homeY` are 0) |
| `fixeddestination.csv` (legacy) | `location` | location id of the fixed destination (`locationX`/`locationY` are 0) |
| `fixeddestinations.csv` (modern) | `locationId`, `locationZoneId` | location id and its zone |

The legacy `opportunity.csv` is still written for evaluation; the short-term model does not read it.

## Parsing in the short-term model

```kotlin
zones(sealed = true) {
    loadZones(zoneCsv())
}
locations(sealed = true) {
    loadLocations(locationCsv())   // location.csv in sourceFiles.dataRepo, cached binary
    addZoneCentroids()             // centroid location of every zone (local id 0)
}
households {
    loadHouseholds(householdCsv())   // homeLocation: a location id of location.csv
    assignHouseholdLocation()        // keeps specific locations, only zone-level homes get a new location
}
persons {
    plannedActivities {
        loadActivities(plannedActivityCsv())
        fixedDestinations(homeActivity = TutorialActivity.HOME, fixedDestinationCsv())   // location ids
    }
}
loadDestinationChoiceModel(::tutorialDestinationChoiceModelWith)   // chooses zones
addOpportunityChoice()                                            // then an opportunity in the zone
```

* `locationCsv()` reads `sourceFiles.locationCSV` with `LocationCsvParser`: the zone of a location is taken from its
  id, the coordinate is WGS84 (`x` = longitude), the road access from `road_id`/`road_pos`. Rows with a `purpose`
  become `OpportunityLocation`s; decoding the purpose code requires a config with activity types
  (`ActivityTypesConfig`). Files without the `purpose` column are read as plain locations.
* `addZoneCentroids()` adds the zone centroids, so zone-level destinations are found in the location repository.
  Files of the synthesis already contain them; adding them again replaces them.
* Households and fixed destinations reference locations by id. Legacy files with coordinates instead of ids still
  work: the parser creates a new location per row. If such a file is read from its binary cache, the created locations
  are restored from a companion cache file (`CachedCreatedLocations`).
* `addOpportunityChoice()` wraps the destination choice model (`withOpportunityChoice`): the model selects a zone,
  then an opportunity of the trip purpose in that zone is drawn weighted by attractivity, with the same random
  generator. If the zone has no opportunity of the purpose, the zone centroid is kept. Add filters to the destination
  choice model before this step.
* Activities therefore take place at specific locations: `getLocation(activity.location).position` is the coordinate
  of the home, the fixed destination or the chosen opportunity.

Delete the binary caches (e.g. `results/short-term/cache`) after changing the framework version, they are not
compatible across versions.
