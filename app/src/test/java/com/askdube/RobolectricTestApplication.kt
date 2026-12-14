package com.askdube

import android.app.Application

/**
 * Robolectric tests that exercise isolated UI, parser and in-memory Room components must not
 * start the production SQLCipher database or Android Keystore lifecycle.
 */
class RobolectricTestApplication : Application()
