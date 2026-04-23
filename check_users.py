import sys
import os

# Add the project root to sys.path so we can import from backend.app
sys.path.append(os.getcwd())

try:
    from backend.app import app, db, User
    with app.app_context():
        # Check current DB path
        print(f"DB URI: {app.config['SQLALCHEMY_DATABASE_URI']}")
        users = User.query.all()
        print(f"Users found: {[u.username for u in users]}")
except Exception as e:
    print(f"Error: {e}")
