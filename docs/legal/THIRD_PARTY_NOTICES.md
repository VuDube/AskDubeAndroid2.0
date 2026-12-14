# Third-party notices

## SQLCipher for Android Community Edition

AskDube uses SQLCipher for Android Community Edition **4.21.0** for encrypted Room/SQLite storage.

Copyright (c) 2008-2026, ZETETIC, LLC.

The complete SQLCipher Community Edition license is included in the Android application at **Help, Diagnostics & About → Open-source notices → View full licence** and in the resource `app/src/main/res/raw/sqlcipher_community_license.txt`.

The Community Edition may be used in closed-source software subject to reproducing the required copyright notice, license conditions and disclaimer in the distributed application and documentation. The complete license text is reproduced in the resource file. Additional notices for transitive dependencies remain subject to the corresponding upstream licenses.

Upstream references:
- SQLCipher for Android: https://github.com/sqlcipher/sqlcipher-android
- Community Edition licensing: https://www.zetetic.net/sqlcipher/community/
- Android integration and Room 2 `SupportOpenHelperFactory`: https://www.zetetic.net/sqlcipher/sqlcipher-for-android-community/
- Plaintext SQLite export/migration: https://www.zetetic.net/sqlcipher/encrypting-plaintext-databases/

## Important security boundary

SQLCipher protects the Room database, including structured matter data, extracted text, FTS tables, audit records and database metadata. It does **not** encrypt the separate original document files in the app's `filesDir/vault`. Those originals and any other file-based derivatives remain a separate blocking encryption workstream. Cloud backup and sync remain disabled until file encryption and portable key recovery are implemented and verified.
