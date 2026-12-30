"""How the tables change from version to version.

An update that doesn't start is taken back, and then the version before has to work with the newer tables. So a migration only adds, and
writes the oldest migration whose version still can into `meta.oldest_reader`. What can't be done by adding takes two updates.
"""
