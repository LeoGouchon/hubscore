# [1.7.0](https://github.com/LeoGouchon/hubscore/compare/v1.6.0...v1.7.0) (2026-12-28)


### Features

* **kickerMatch:** record live matches ([#69](https://github.com/LeoGouchon/hubscore/issues/69)) ([ed6d950](https://github.com/LeoGouchon/hubscore/commit/ed6d950043ed1138444de3798b34682f3f41e535))

# [1.6.0](https://github.com/LeoGouchon/hubscore/compare/v1.5.0...v1.6.0) (2026-12-22)


### Bug Fixes

* **kicker:** create access codes and count their usage ([#63](https://github.com/LeoGouchon/hubscore/issues/63)) ([fe08bd8](https://github.com/LeoGouchon/hubscore/commit/fe08bd884703d14398fd6fba0086e923532c6cbe))


### Features

* **kicker:** add player achievements ([#61](https://github.com/LeoGouchon/hubscore/issues/61)) ([376d4c3](https://github.com/LeoGouchon/hubscore/commit/376d4c35db96d8474b073d8f5deefa0fbef49699))
* **kicker:** estimate win chance from goal difference ([#62](https://github.com/LeoGouchon/hubscore/issues/62)) ([f01da17](https://github.com/LeoGouchon/hubscore/commit/f01da1750934c487ff6ef5841aa317f27db86f06))
* **security:** protect the public api ([#64](https://github.com/LeoGouchon/hubscore/issues/64)) ([f98e2b7](https://github.com/LeoGouchon/hubscore/commit/f98e2b776290a789356f62438f5a27677b55c898))


### Performance Improvements

* **kicker:** recalculate elo in memory in a single transaction ([#60](https://github.com/LeoGouchon/hubscore/issues/60)) ([3a88194](https://github.com/LeoGouchon/hubscore/commit/3a881947bf8210fa3fb96a6c1832c2901722a333))

# [1.5.0](https://github.com/LeoGouchon/hubscore/compare/v1.4.0...v1.5.0) (2026-11-29)


### Features

* **kicker:** hide inactive players from global ranking ([#58](https://github.com/LeoGouchon/hubscore/issues/58)) ([edd5b1f](https://github.com/LeoGouchon/hubscore/commit/edd5b1f72789e0af38870a356dc0bf5304aa928f))

# [1.4.0](https://github.com/LeoGouchon/hubscore/compare/v1.3.0...v1.4.0) (2026-08-21)


### Features

* **auth:** implement oidc auth service ([#53](https://github.com/LeoGouchon/hubscore/issues/53)) ([c382552](https://github.com/LeoGouchon/hubscore/commit/c382552c4c36c53223bd6f786fec291b8e112b5f))
* **squash:** remove squash field and endpoints ([#54](https://github.com/LeoGouchon/hubscore/issues/54)) ([ea39c65](https://github.com/LeoGouchon/hubscore/commit/ea39c6512156c37f9fe09cb73590d5ad720df1dc))

# [1.3.0](https://github.com/LeoGouchon/hubscore/compare/v1.2.0...v1.3.0) (2026-07-14)

### Bug Fixes

* **kickerMatches:** hide elo visibility when min ranked matches is not met
  ([#48](https://github.com/LeoGouchon/hubscore/issues/48))
  ([f09c932](https://github.com/LeoGouchon/hubscore/commit/f09c932ff35b14aa2e6135dae7a40929afeb23d1))
* **kickerStats:** api return seasons stats even if no match has been played
  ([#47](https://github.com/LeoGouchon/hubscore/issues/47))
  ([b8d77d8](https://github.com/LeoGouchon/hubscore/commit/b8d77d8b6498d7522f6eceb23d99c58ddbb02eff))

### Features

* **kickerMatches:** create access code to be able to create match without being logged
  ([#49](https://github.com/LeoGouchon/hubscore/issues/49))
  ([aea1d8f](https://github.com/LeoGouchon/hubscore/commit/aea1d8fbe9c544cd588442fca865f2b60c491051))

# [1.2.0](https://github.com/LeoGouchon/hubscore/compare/v1.1.1...v1.2.0) (2026-06-22)

### Features

* **kickerStats:** add quartil and max min on elo player history controller
  ([#45](https://github.com/LeoGouchon/hubscore/issues/45))
  ([26afa48](https://github.com/LeoGouchon/hubscore/commit/26afa48112cb26fb1aac00e0e2fc640f32dc9ba7))

## [1.1.1](https://github.com/LeoGouchon/hubscore/compare/v1.1.0...v1.1.1) (2026-06-14)

### Bug Fixes

* **auth:** logout was not exclude from jwt protection
  ([ce70d3a](https://github.com/LeoGouchon/hubscore/commit/ce70d3af06eeaa6ce1452ed7b18675428e51a003))

# [1.1.0](https://github.com/LeoGouchon/hubscore/compare/v1.0.1...v1.1.0) (2026-06-08)

### Features

* **kickerMatches:** add more data on GET endpoints ([#41](https://github.com/LeoGouchon/hubscore/issues/41))
  ([7a25d9d](https://github.com/LeoGouchon/hubscore/commit/7a25d9d05dad58446282e866e9d291c4b145996b))

## [1.0.1](https://github.com/LeoGouchon/hubscore/compare/v1.0.0...v1.0.1) (2026-03-31)

### Bug Fixes

* **kickerMatches:** special character from player names were transformed
  ([#37](https://github.com/LeoGouchon/hubscore/issues/37))
  ([5e2c2d9](https://github.com/LeoGouchon/hubscore/commit/5e2c2d9f417662971284e51cddaa635c4fb06ca1))

# 1.0.0 (2026-03-02)

### Bug Fixes

* **apiEndpoint:** fix endpoint id type to fit with current db id format
  ([71dab2f](https://github.com/LeoGouchon/hubscore/commit/71dab2fed695e61e63afe2cdd11b2deecfe04894))
* **auth:** fix /me and /refresh-token to fit with endpoint
  ([4b45af8](https://github.com/LeoGouchon/hubscore/commit/4b45af8cdd82854c89351e89de73d7ea32fee086))
* **controller:** add v1 to endpoint
  ([6a89f62](https://github.com/LeoGouchon/hubscore/commit/6a89f629b3d50b0121d63fc82531a604f671d152))
* **controller:** add v1 to endpoint
  ([f3087ad](https://github.com/LeoGouchon/hubscore/commit/f3087ad8fb73fc714901f9279c15c41fdec37d39))
* **cookie:** add domain to refreshToken cookie
  ([17cd784](https://github.com/LeoGouchon/hubscore/commit/17cd784977d2e7697996c33ab177fa035862b814))
* **cookie:** add domain to refreshToken cookie
  ([8a90313](https://github.com/LeoGouchon/hubscore/commit/8a9031377525227ac14751c6198e626cf9d6583b))
* **cookie:** add domain to refreshToken cookie
  ([3e1699a](https://github.com/LeoGouchon/hubscore/commit/3e1699a9eb5bb06dcd822b0679f076d5f18b4b29))
* **cookie:** add domain to refreshToken cookie
  ([27c7092](https://github.com/LeoGouchon/hubscore/commit/27c70924644896c5d6877fb0071ccfc5b0456b15))
* **cookie:** set cookie secure for the prod
  ([cf250e7](https://github.com/LeoGouchon/hubscore/commit/cf250e7f4eaf3fd0f6196e6c4f9107bb476b48aa))
* **cookie:** set cookie secure for the prod
  ([053c2d8](https://github.com/LeoGouchon/hubscore/commit/053c2d8e8b4b817e91c3602fee1da8ffca33169a))
* **deploy:** fix export / build
  ([390a54b](https://github.com/LeoGouchon/hubscore/commit/390a54b5e6a5cccab0a47efa1b725124bfb6a07c))
* **deploy:** fix export / build and add ping endpoint
  ([fe6144f](https://github.com/LeoGouchon/hubscore/commit/fe6144fb33b62d00952ab752da1a506e9c12be0b))
* **deploy:** fix test :)
  ([90db808](https://github.com/LeoGouchon/hubscore/commit/90db80826a871deca7020a82c05c5db2b89a55ee))
* **endpoint API:** pass endpoint as regex to add variable paths
  ([aa46277](https://github.com/LeoGouchon/hubscore/commit/aa4627756a63a73a4b776f688dd1113d92fc4bd3))
* **hikari:** close connection before neon db closed
  ([984857e](https://github.com/LeoGouchon/hubscore/commit/984857e355b9592abf10278598bbff88ef707dca))
* **hikari:** close connection before neon db closed
  ([13d0a7e](https://github.com/LeoGouchon/hubscore/commit/13d0a7eb7d8a3fff43b276db243d5d8c35af03c3))
* **invitation:** fix invitation and make user dependancies delete in cascade
  ([55ee7ee](https://github.com/LeoGouchon/hubscore/commit/55ee7ee3dbba69424a32ab74c48b99a56e946e5e))
* **kicker match:** fix the 1v1 that returned an error
  ([f582998](https://github.com/LeoGouchon/hubscore/commit/f582998c85e6cc3021a2214891fc57da20196ee5))
* **kicker-elo:** fix the return rank that has included player without the 10 first games
  ([4a067d3](https://github.com/LeoGouchon/hubscore/commit/4a067d346ac3e1911ef93894c3d82e70a68e4add))
* **kickerElo:** patch the ELO calculation with new variable values
  ([1698957](https://github.com/LeoGouchon/hubscore/commit/1698957389d37a62d4ee0bdc8ace55a5eeec1e3e))
* **kickerElo:** recovered dates were incorrect. Recover date is now from the kicker match table instead of the kicker
  elo table ([aa881c6](https://github.com/LeoGouchon/hubscore/commit/aa881c60bc6b02be83e69a2a4f138e9abb25a476))
* **kickerMatch:** fix DB about cascade deleting
  ([1044c7f](https://github.com/LeoGouchon/hubscore/commit/1044c7f781f7e358feb16a8dbcb85395db5775c1))
* **kickerMatch:** fix id format on controller
  ([f8ce499](https://github.com/LeoGouchon/hubscore/commit/f8ce499784abeec660efa00f00ffb088980fb875))
* **kickerMatch:** fix the create match endpoint
  ([ed6d169](https://github.com/LeoGouchon/hubscore/commit/ed6d169c92ac44662e39e5e509bcf54837e611f3))
* **kickerMatch:** fix the POST endpoint
  ([5019589](https://github.com/LeoGouchon/hubscore/commit/50195896fc96f7a5a855cce84922bbcd25dc2ff5))
* **kickerMatch:** fix the POST endpoint
  ([a32d8d0](https://github.com/LeoGouchon/hubscore/commit/a32d8d0a8379f006246f2a283d039069339793f5))
* **kickerMatch:** refresh the materialized view after kicker match transaction
  ([#30](https://github.com/LeoGouchon/hubscore/issues/30))
  ([5c78298](https://github.com/LeoGouchon/hubscore/commit/5c782986090326707edaf061dabcaf3da5ce7db4))
* **kickerSeasonal:** fix quarter definition
  ([ab39814](https://github.com/LeoGouchon/hubscore/commit/ab398143236bb0a7005da96fe011fb817ac616aa))
* **kickerStats:** global history was on elo seasonal and not on elo
  ([d080e32](https://github.com/LeoGouchon/hubscore/commit/d080e328354667ed0fd4aa79b2966df76819eb28))
* **matches:** fix complex-filters ([#18](https://github.com/LeoGouchon/hubscore/issues/18))
  ([d8bfe25](https://github.com/LeoGouchon/hubscore/commit/d8bfe257fb568894f53c5d9ff19b71a4686b2927))
* **me:** refacto /me endpoint
  ([b02e35c](https://github.com/LeoGouchon/hubscore/commit/b02e35cee2c0d919c2c4de71e3ceb4ee36032d25))
* **me:** refacto /me endpoint
  ([ce6fb7f](https://github.com/LeoGouchon/hubscore/commit/ce6fb7fad6504a771aacdb708d4a7143f108e4dc))
* **player / kicker match:** remove the auth interceptor on GET methods
  ([2ab43b3](https://github.com/LeoGouchon/hubscore/commit/2ab43b3a094ccbcd3feb88203903c12ce1934868))
* **refreshToken:** remove the token when use /logout endpoint
  ([a0830a6](https://github.com/LeoGouchon/hubscore/commit/a0830a625a7ad6994d1ea78582e2501a107a0c93))
* **refreshToken:** remove the token when use /logout endpoint
  ([6059ec1](https://github.com/LeoGouchon/hubscore/commit/6059ec1e96532a67bac98d56b4cbada408d10939))
* **refreshToken:** remove the token when use /logout endpoint
  ([64457aa](https://github.com/LeoGouchon/hubscore/commit/64457aa6550b6dad1497022ca20da0ea15fd8cd3))
* **season kicker:** fix the elo returned by endpoint for season stats
  ([1e0b69a](https://github.com/LeoGouchon/hubscore/commit/1e0b69a08791e738798533101a1c7fc5a551f0f5))
* **seasonal:** fix services that are transactional but not annotate like it
  ([3147517](https://github.com/LeoGouchon/hubscore/commit/3147517ef8dc4c956cc49ffe61670a323ed6e346))
* **security:** cors and circular dependencies errors
  ([989931c](https://github.com/LeoGouchon/hubscore/commit/989931c7ba02ba31ea51f922f096bd0fe79296f6))
* **squash match:** fix the regex of the id for delete match endpoint, it is now corresponding to a uuid
  ([3cc01d9](https://github.com/LeoGouchon/hubscore/commit/3cc01d947239669d4dea2f8eb2ad917efdf6f357))
* **squash stats:** fix error in stomps count calculation
  ([c3b5dd1](https://github.com/LeoGouchon/hubscore/commit/c3b5dd14ae53a46909b3e2519611f0db04adf93d))
* **token:** fix sign in error about crypt password
  ([406905c](https://github.com/LeoGouchon/hubscore/commit/406905c307b26af4028b9ea138c1973847a9bb3a))
* **token:** fix the path of the refresh-token to fit the new api endpoint
  ([a32284c](https://github.com/LeoGouchon/hubscore/commit/a32284c18bb438ae2902541a4b8a1ff0b4932f52))

### Features

* **app:** add babyfoot.leogouchon.com to cors policy
  ([f7ba1a5](https://github.com/LeoGouchon/hubscore/commit/f7ba1a52d205da16c27a1809397055017668e099))
* **getMatches:** create new endpoint to recover session dates
  ([2779054](https://github.com/LeoGouchon/hubscore/commit/277905497022c56599030e8d7c8fd2ebb26cfde5))
* **id:** transform id from Long type to UUID type
  ([a91173b](https://github.com/LeoGouchon/hubscore/commit/a91173bb0e8a7dca60a8af74b6ebf4675e67c4eb))
* **id:** transform id from Long type to UUID type
  ([f496db8](https://github.com/LeoGouchon/hubscore/commit/f496db8b1df707bed6628c576f6a0d099bd7cdc8))
* **init:** flyway is now controlling db migration
  ([38d0856](https://github.com/LeoGouchon/hubscore/commit/38d0856b1af1eb33005c1eb39dba54f66e341bfa))
* **init:** flyway is now controlling db migration + lauchn fix
  ([6f2c521](https://github.com/LeoGouchon/hubscore/commit/6f2c521e83394cecc93035275e2e6d0fe26245db))
* **kicker elo:** fix request
  ([fb224fa](https://github.com/LeoGouchon/hubscore/commit/fb224faf3cf8f73233f4f0a686ced5a556ce1a43))
* **kicker match:** add date order in filter
  ([ba15589](https://github.com/LeoGouchon/hubscore/commit/ba15589c3b5e5f9f794c6f77cdebc723b8e19850))
* **kicker-elo:** add last week rank and elo in the globalStatsKicker response
  ([d8eb70e](https://github.com/LeoGouchon/hubscore/commit/d8eb70e40e52cacaf2939eab96928709414d79c8))
* **kicker-elo:** add last week rank and elo in the globalStatsKicker response
  ([8b59aa0](https://github.com/LeoGouchon/hubscore/commit/8b59aa06a54b80086b8ed703de4830bb96c519fc))
* **kicker-elo:** kicker elo !
  ([8bf303e](https://github.com/LeoGouchon/hubscore/commit/8bf303ed9481c059507ff5f0cd4e9c285503563e))
* **kicker-season:** add new endpoint about seasons and season getter
  ([66dad57](https://github.com/LeoGouchon/hubscore/commit/66dad57edb50fbf5e4d657bece5577ff44597a1c))
* **Kicker-season:** create kicker trimester season
  ([2e1278c](https://github.com/LeoGouchon/hubscore/commit/2e1278c9a432588480c4380b2c699f69142f3f1b))
* **kicker:** add last five matches to globalStats endpoint
  ([70585d1](https://github.com/LeoGouchon/hubscore/commit/70585d1075ad34b82d1df76dc1530506481fc6ec))
* **kicker:** create kicker general stats endpoint
  ([2b25b1f](https://github.com/LeoGouchon/hubscore/commit/2b25b1fda2e462c1c7aedf7fec0aa82cb520aa0d))
* **kicker:** create kicker match table in database and rename files to be more comprehensive
  ([095f3fd](https://github.com/LeoGouchon/hubscore/commit/095f3fd07e5bdbaad48b0e42a287d2e7ddb36424))
* **kickerElo:** add endpoint to get matrix of possible results
  ([14855a2](https://github.com/LeoGouchon/hubscore/commit/14855a262a3f087ff8630731591d44f297998605))
* **kickerMatch:** add created by column on kicker match
  ([64c12df](https://github.com/LeoGouchon/hubscore/commit/64c12df13e1c5fa0544e38e8a93130c792d49f7d))
* **kickerMatch:** user can now delete a kicker match
  ([9ea578b](https://github.com/LeoGouchon/hubscore/commit/9ea578b073c92d9465c4c6f1581a3e4614646bcc))
* **KickerScore:** add endpoint to get result depending of delta ELO and loser score result
  ([aedff61](https://github.com/LeoGouchon/hubscore/commit/aedff612d4a139433d70cbac84a3a58334dd1029))
* **Match && token:** add Pagination on getMatches endpoint && refacto token (bearer accesstoken && refreshtoken)
  ([39662a9](https://github.com/LeoGouchon/hubscore/commit/39662a97a2dd66691f2a282e5ce41cbc0da9b42b))
* **Match:** add Pagination on getMatches endpoint
  ([a93c623](https://github.com/LeoGouchon/hubscore/commit/a93c6235230c0c337d8cc4906157c0de5b88f8cd))
* **ping:** ping endpoint to stay backend living
  ([10b8a5c](https://github.com/LeoGouchon/hubscore/commit/10b8a5c14754519e3775580dfb290df786b1de15))
* **Player & User:** add pagination on player and user request
  ([9865bd6](https://github.com/LeoGouchon/hubscore/commit/9865bd65bcd54fc274b0de98b0378eab96c97685))
* **player:** need to connect a team when creating player
  ([afb814d](https://github.com/LeoGouchon/hubscore/commit/afb814da0c6bab701abdfa138195e70ff0df5324))
* **readme:** add readme
  ([37ee589](https://github.com/LeoGouchon/hubscore/commit/37ee5897bcdc7c6c07af8b910625af63a6959e88))
* **refresh-token:** add cron service to delete too old revoked refresh token to avoid to feed the table for nothing
  ([7ea0a5f](https://github.com/LeoGouchon/hubscore/commit/7ea0a5f9274037367c712a6e18915333ec4acba4))
* **register:** add and must have invitation token during register
  ([e228f1b](https://github.com/LeoGouchon/hubscore/commit/e228f1bcd82c3dd7809ddad3909bbbfbe2208901))
* **register:** add and must have invitation token during register
  ([4fe62f6](https://github.com/LeoGouchon/hubscore/commit/4fe62f637243929836968ceea698ec4656ab40f3))
* **season match resume:** add total players and total matches
  ([e23dfdd](https://github.com/LeoGouchon/hubscore/commit/e23dfdd7859c63f37d0e81d388b113567e735370))
* **service:** add interface for services
  ([28851d4](https://github.com/LeoGouchon/hubscore/commit/28851d40ae4b95e624833e58fa088b9ab0824e6c))
* **sessionStat:** add quick stat for the accordion header in front
  ([5aeba17](https://github.com/LeoGouchon/hubscore/commit/5aeba175fe8002b58b8aeab8b527ea94872f4de5))
* **squash-stats:** add players stats
  ([15537e8](https://github.com/LeoGouchon/hubscore/commit/15537e8466a854a715e4d2774e52e71ebbe0edc9))
* **squash-stats:** fix projection return for global stats
  ([246de47](https://github.com/LeoGouchon/hubscore/commit/246de47f3c58b7e23144eb847e9539a0d9ce951e))
* **squash:** add overall stats !
  ([b9829c6](https://github.com/LeoGouchon/hubscore/commit/b9829c638ff8b1afb7ba1c66e670a6e897f8180b))
* **squash:** fix stomp match count
  ([e12b00d](https://github.com/LeoGouchon/hubscore/commit/e12b00d2bcdbdec797b1f79f957032e6e12f8d0c))
* **squash:** limit to 5 closed and stomped scores
  ([e951eae](https://github.com/LeoGouchon/hubscore/commit/e951eae89e521d8eb91b9a1faa583c60718c8f6c))
* **SquashStats:** replace endpoints about stats to be independant from matches. Also add new stats
  ([fc4f938](https://github.com/LeoGouchon/hubscore/commit/fc4f938838f8102a82947c11206fad4beded0a7f))
* **statKickerPlayer:** create all request and DTO (oops fat commit sorry)
  ([ad567b3](https://github.com/LeoGouchon/hubscore/commit/ad567b30efedda910700993d06afc320661c8114))
* **statKickerPlayer:** create all request and DTO (oops fat commit sorry)
  ([84541e2](https://github.com/LeoGouchon/hubscore/commit/84541e23fa6e40afad9cd756c7a478aff742d572))
* **swagger:** add swagger to the project
  ([b33b577](https://github.com/LeoGouchon/hubscore/commit/b33b577212977f2390e7bf474b6b09cec9d86df2))
* **teams:** add endpoint to get teams
  ([f39d6d4](https://github.com/LeoGouchon/hubscore/commit/f39d6d4cfbd199bb00421a75ee66c81802e729d4))
* **teams:** add teams table and add some new filters to endpoint for player to avoid getting player from another sport
  ([a95a0e9](https://github.com/LeoGouchon/hubscore/commit/a95a0e97c064e300a1c1e95d11369f93eefab2d9))
* **users:** improve swagger documentation about endpoints
  ([1165724](https://github.com/LeoGouchon/hubscore/commit/11657245b331190ccf70ac80fe3dc89653246ab5))
