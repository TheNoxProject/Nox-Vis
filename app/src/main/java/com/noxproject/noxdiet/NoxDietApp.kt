package com.noxproject.noxdiet

import android.app.Application

/**
 * Application entry point. Phase 1 keeps it minimal; later phases create the dependency
 * container here (database, preferences, AI engine) so every screen and the widget share it.
 */
class NoxDietApp : Application()
