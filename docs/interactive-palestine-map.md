# Qaryati village map

The homepage reads all pages of the existing public village collection, independently of the directory filters. Selecting a village uses its existing public geography fields and loads only its approved population history, anonymously. The preview and print card use the same latest-year, revision and competing-evidence rules. The details button opens the existing village view.

## Run and check

Start the existing API at `http://localhost:8080`. In `frontend`, run `npm.cmd ci`, then `npm.cmd run dev`, and open `http://localhost:5173`. The build command is `npm.cmd run build`. Run `npm.cmd run lint` and `node --test src/villageCard.test.mjs src/map/mapData.test.mjs` in the same directory.

Leaflet 1.9.4 provides geographic projection, tile display, fitting, panning and keyboard navigation. The direct integration works with the installed React 19 and keeps Leaflet lifecycle management inside one component. Leaflet.markercluster 1.5.3 adds clustering and spiderfying coincident locations. The native village selector also reaches individual villages at every zoom level.

## Geographic sources

- The normal view fits the historic-Palestine regional extent used by the project's existing geocoder. The olive overlay specifically represents the State of Palestine ADM0 administrative geometry (West Bank and Gaza). geoBoundaries gbOpen, ID `PSE-ADM0-62339095`, represents 2021. The source credits IMB processing of Sentinel-2 land cover. The packaged file preserves the publisher's simplified geometry. [geoBoundaries metadata](https://www.geoboundaries.org/api/current/gbOpen/PSE/ADM0/) · [Pinned geometry](https://www.geoboundaries.org/data/snapshots/1c423398df24ddf6e730b116567d2181c9782778d0459c3f3b76ca2f9f12b6bc/gbOpen/PSE/ADM0/geoBoundaries-PSE-ADM0_simplified.geojson) · [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/)
- The interactive street map uses on-demand standard tiles from OpenStreetMap contributors. The boundary, pins, selector and previews remain usable if tiles are unavailable. [OSM copyright and attribution](https://www.openstreetmap.org/copyright) · [Tile usage policy](https://operations.osmfoundation.org/policies/tiles/)
- The public API on 6 December 2026 supplied coordinates for Battir, Artas, Nahhalin and Husan. Each corresponds to a populated place in Bethlehem governorate. The API exposes stored latitude and longitude without a separate verification flag. Administrative coordinate provenance is held in the audit system. Gazetteer spellings and representative points can differ slightly. [Battir](https://www.geonames.org/284376/) · [Artas](https://www.geonames.org/284868/) · [Nahhalin](https://www.geonames.org/282593/) · [Husan](https://www.geonames.org/283643/)

## Coordinate review queue, 6 December 2026

These 16 villages had missing coordinates in the running public catalog. Each candidate below is a GeoNames populated-place record matched by locality name or alias and tested for containment inside its expected governorate using the full gbOpen PSE ADM2 polygons (Open Data Watch, `PSE-ADM2-87354302`). Dūrā al Qar‘ is the gazetteer's spelling of دورا القرع. The point represents the settlement at gazetteer precision. This table is review material and is independent of the map code. [GeoNames Palestine extract](https://download.geonames.org/export/dump/PS.zip) · [GeoNames terms](https://www.geonames.org/export/) · [Governorate metadata](https://www.geoboundaries.org/api/current/gbOpen/PSE/ADM2/)

| Locality | Governorate | Latitude | Longitude | GeoNames record |
| --- | --- | ---: | ---: | --- |
| وادي فوكين | بيت لحم | 31.70701 | 35.10366 | [281356](https://www.geonames.org/281356/) |
| الولجة | بيت لحم | 31.73261 | 35.16194 | [8537207](https://www.geonames.org/8537207/) |
| عين قينيا | رام الله والبيرة | 31.92653 | 35.14994 | [284501](https://www.geonames.org/284501/) |
| عابود | رام الله والبيرة | 32.01637 | 35.06833 | [285285](https://www.geonames.org/285285/) |
| دورا القرع | رام الله والبيرة | 31.95863 | 35.22714 | [284010](https://www.geonames.org/284010/) |
| رأس كركر | رام الله والبيرة | 31.94240 | 35.10773 | [282185](https://www.geonames.org/282185/) |
| سبسطية | نابلس | 32.27562 | 35.19873 | [282108](https://www.geonames.org/282108/) |
| عصيرة الشمالية | نابلس | 32.25124 | 35.26716 | [284593](https://www.geonames.org/284593/) |
| بيت فوريك | نابلس | 32.17689 | 35.33541 | [284339](https://www.geonames.org/284339/) |
| بيت دجن | نابلس | 32.19303 | 35.37127 | [284343](https://www.geonames.org/284343/) |
| بورين | نابلس | 32.18452 | 35.25015 | [284214](https://www.geonames.org/284214/) |
| عورتا | نابلس | 32.16108 | 35.28388 | [284547](https://www.geonames.org/284547/) |
| عقربا | نابلس | 32.12495 | 35.34547 | [284922](https://www.geonames.org/284922/) |
| قريوت | نابلس | 32.07004 | 35.29432 | [282423](https://www.geonames.org/282423/) |
| قصرة | نابلس | 32.08543 | 35.33005 | [282283](https://www.geonames.org/282283/) |
| طلوزة | نابلس | 32.27056 | 35.29496 | [281662](https://www.geonames.org/281662/) |

## Applied coordinate verification, 6 December 2026

The existing Nominatim geocoding workflow was used for 12 localities. Each successful match was a populated-place or village
suggestion in the expected governorate, and the Nominatim position was compared with the GeoNames candidate above.
The provider result was then applied through `POST /api/v1/villages/{id}/geocode/apply`; the backend recorded the
`nominatim:{placeId}` provenance and no complete village representation was replaced.

| Applied locality | Village ID | Latitude | Longitude | Nominatim place ID | Verification |
| --- | ---: | ---: | ---: | ---: | --- |
| وادي فوكين | 5 | 31.7073978 | 35.1034654 | 47322560 | Village match; close to GeoNames 281356 |
| الولجة | 6 | 31.7306702 | 35.1613881 | 47359606 | Village match; close to GeoNames 8537207 |
| عابود | 8 | 32.0155521 | 35.0690630 | 430294513 | Village match; close to GeoNames 285285 |
| دورا القرع | 9 | 31.9591093 | 35.2293425 | 48160811 | Village match; close to GeoNames 284010 |
| رأس كركر | 10 | 31.9423436 | 35.1043549 | 425547758 | Village match; close to GeoNames 282185 |
| سبسطية | 11 | 32.2758129 | 35.1952115 | 210858024 | Village match; close to GeoNames 282108 |
| بيت فوريك | 13 | 32.1791437 | 35.3349466 | 210544921 | Town match; close to GeoNames 284339 |
| بيت دجن | 14 | 32.1919488 | 35.3721377 | 210299288 | West Bank village match; separate Israeli localities excluded |
| بورين | 15 | 32.1832213 | 35.2500628 | 210498486 | Village match; close to GeoNames 284214 |
| عورتا | 16 | 32.1616248 | 35.2857681 | 210593296 | Village match; close to GeoNames 284547 |
| عقربا | 17 | 32.1269871 | 35.3438171 | 208252724 | Town match; close to GeoNames 284922 |
| قريوت | 18 | 32.0707336 | 35.2937056 | 210063667 | Village match; close to GeoNames 282423 |

## Administrator-reviewed manual coordinate updates, 6 December 2026

Four localities could not be resolved reliably by the existing Nominatim workflow. Their GeoNames coordinates were
cross-checked against Mapcarta and then applied by the administrator through `PUT /api/v1/villages/{id}`. The complete
current village representation was preserved; only `latitude` and `longitude` changed. These are manual-coordinate
updates, not Nominatim provenance records. The existing audit mechanism recorded the before and after coordinate pairs.

| Locality | Village ID | Latitude | Longitude | GeoNames | Mapcarta cross-check |
| --- | ---: | ---: | ---: | --- | --- |
| عين قينيا | 7 | 31.92653 | 35.14994 | [284501](https://www.geonames.org/284501/) | [Mapcarta 12914680](https://mapcarta.com/12914680) |
| عصيرة الشمالية | 12 | 32.25124 | 35.26716 | [284593](https://www.geonames.org/284593/) | [Mapcarta 12914864](https://mapcarta.com/12914864) |
| قصرة | 19 | 32.08543 | 35.33005 | [282283](https://www.geonames.org/282283/) | [Mapcarta 12910244](https://mapcarta.com/12910244) |
| طلوزة | 20 | 32.27056 | 35.29496 | [281662](https://www.geonames.org/281662/) | [Mapcarta 12909002](https://mapcarta.com/12909002) |

### Apply one reviewed location

1. Sign in through the existing administrator workflow. Look up the village by name and governorate using the API and read its current coordinates. Skip records with either field already populated for separate review.
2. Request `GET /api/v1/villages/{actualId}/geocode`. Compare the suggestion's Arabic or alternate name, governorate, populated-place type and position with the linked gazetteer record. A heritage site, facility or administrative-area centroid is insufficient. Leave the location unresolved if the evidence is ambiguous.
3. Re-read the village immediately before applying and coordinate with other editors. The existing apply endpoint has no missing-only precondition. Obtain the session CSRF token through `GET /api/v1/auth/csrf`, then submit the chosen **Nominatim suggestion's** `placeId` to `POST /api/v1/villages/{actualId}/geocode/apply` with the returned CSRF header. GeoNames IDs in this table are references and cannot be submitted as Nominatim IDs.
4. Confirm the returned coordinates, the audited provider and place ID, and the marker after reloading the homepage. Retain the GeoNames cross-check with the review evidence. The server applies the provider's resolved coordinates. [Existing geocoding workflow](adr/ADR-006-external-geocoding.md)

## Photographs

All 20 villages in this catalog have a local photograph. The intro shows a separately captioned view of Battir. The [photograph register](../frontend/src/map/photographs.json) lists the original Commons file, creator, license, license link, Arabic image description and local filename for each image. The images are resized and converted to WebP by Qaryati. The resized versions retain their respective licenses. The app crops images to fit the cards and links to the author credit on the source page and to the license.

The collection includes CC BY 3.0, CC BY-SA 3.0, CC BY-SA 4.0, one public-domain dedication (Awarta), and the Free Art License (Nedaljo's view of Asira ash Shamaliya). Match new assets by Arabic village name **and** governorate. A different governorate, a missing entry or a failed image load shows the olive fallback. Add a verified local WebP and its register entry together.
