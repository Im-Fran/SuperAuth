package cl.franciscosolis.superauth.global

import cl.franciscosolis.simplecoreapi.module.requireModule
import cl.franciscosolis.simplecoreapi.modules.database.Database
import cl.franciscosolis.simplecoreapi.modules.database.DatabaseModule
import java.io.File

fun testDatabase(folder: File): Database = requireModule<DatabaseModule>().sqlite(folder, File(folder, "test.db"))
