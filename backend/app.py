from flask import Flask, request, jsonify
from flask_sqlalchemy import SQLAlchemy
from flask_jwt_extended import JWTManager, create_access_token, jwt_required, get_jwt_identity
from flask_cors import CORS
import datetime
import os

app = Flask(__name__)
app.config['SQLALCHEMY_DATABASE_URI'] = 'sqlite:///safety_sos.db'
app.config['SQLALCHEMY_TRACK_MODIFICATIONS'] = False
app.config['JWT_SECRET_KEY'] = 'super-secret-key' # Change this in production
CORS(app)

db = SQLAlchemy(app)
jwt = JWTManager(app)

# Root Route for Status Check
@app.route('/')
def home():
    return jsonify({"status": "Safety SOS API is running", "version": "1.0"}), 200

# Database Models
class User(db.Model):
    id = db.Column(db.Integer, primary_key=True)
    username = db.Column(db.String(80), unique=True, nullable=False)
    password = db.Column(db.String(120), nullable=False)
    contacts = db.relationship('Contact', backref='user', lazy=True)

class Contact(db.Model):
    id = db.Column(db.Integer, primary_key=True)
    name = db.Column(db.String(80), nullable=False)
    phone = db.Column(db.String(20), nullable=False)
    user_id = db.Column(db.Integer, db.ForeignKey('user.id'), nullable=False)

class SOSAlert(db.Model):
    id = db.Column(db.Integer, primary_key=True)
    user_id = db.Column(db.Integer, db.ForeignKey('user.id'), nullable=False)
    latitude = db.Column(db.Float, nullable=False)
    longitude = db.Column(db.Float, nullable=False)
    timestamp = db.Column(db.DateTime, default=datetime.datetime.utcnow)
    status = db.Column(db.String(20), default='active') # active, resolved

# Initialize Database
with app.app_context():
    db.create_all()

@app.before_request
def log_request_info():
    print(f"\n--- NEW REQUEST ---")
    print(f"Request: {request.method} {request.path}")
    print(f"Headers: {dict(request.headers)}")
    try:
        print(f"Body: {request.get_data().decode('utf-8')}")
    except:
        print("Body: (could not decode)")
    print(f"--- END REQUEST ---\n", flush=True)

# Auth Endpoints
@app.route('/register', methods=['POST'])
def register():
    try:
        data = request.get_json(force=True)
        if User.query.filter_by(username=data['username']).first():
            return jsonify({"msg": "Username already exists"}), 400
        
        new_user = User(username=data['username'], password=data['password'])
        db.session.add(new_user)
        db.session.commit()
        return jsonify({"msg": "User created"}), 201
    except Exception as e:
        print(f"ERROR in register: {str(e)}")
        return jsonify({"msg": "Internal Server Error"}), 500

@app.route('/login', methods=['POST'])
def login():
    try:
        data = request.get_json(force=True)
        username = data.get('username')
        password = data.get('password')
        print(f"Login attempt: username={username}", flush=True)
        
        user = User.query.filter_by(username=username, password=password).first()
        if user:
            print(f"Login success: user={user.username}", flush=True)
            # Identity must be a string in newer flask-jwt-extended
            access_token = create_access_token(identity=str(user.id))
            return jsonify(access_token=access_token), 200
        
        print(f"Login failed: invalid username or password for {username}", flush=True)
        return jsonify({"msg": "Bad username or password"}), 401
    except Exception as e:
        print(f"ERROR in login: {str(e)}")
        return jsonify({"msg": "Internal Server Error"}), 500

# Contact Management Endpoints
@app.route('/contacts', methods=['GET'])
@jwt_required()
def get_contacts():
    user_id = get_jwt_identity()
    contacts = Contact.query.filter_by(user_id=int(user_id)).all()
    return jsonify([{"id": c.id, "name": c.name, "phone": c.phone} for c in contacts])

@app.route('/contacts', methods=['POST'])
@jwt_required()
def add_contact():
    try:
        user_id = get_jwt_identity()
        data = request.get_json(force=True) # Force parsing as JSON
        if not data or 'name' not in data or 'phone' not in data:
            return jsonify({"msg": "Missing name or phone"}), 400
        
        new_contact = Contact(name=str(data['name']), phone=str(data['phone']), user_id=int(user_id))
        db.session.add(new_contact)
        db.session.commit()
        return jsonify({"msg": "Contact added", "id": new_contact.id}), 201
    except Exception as e:
        print(f"ERROR in add_contact: {str(e)}")
        return jsonify({"msg": "Internal Server Error"}), 500

@app.route('/contacts/<int:contact_id>', methods=['DELETE'])
@jwt_required()
def delete_contact(contact_id):
    user_id = get_jwt_identity()
    contact = Contact.query.filter_by(id=contact_id, user_id=int(user_id)).first()
    if contact:
        db.session.delete(contact)
        db.session.commit()
        return jsonify({"msg": "Contact deleted"}), 200
    return jsonify({"msg": "Contact not found"}), 404

# SOS Alert Endpoints
@app.route('/trigger-sos', methods=['POST'])
@jwt_required()
def trigger_sos():
    try:
        user_id = get_jwt_identity()
        data = request.get_json(force=True)
        alert = SOSAlert(user_id=int(user_id), latitude=data['latitude'], longitude=data['longitude'])
        db.session.add(alert)
        db.session.commit()
        
        # Generate Google Maps Link
        maps_link = f"https://www.google.com/maps?q={data['latitude']},{data['longitude']}"
        
        # In a real app, this would trigger SMS/Notifications
        contacts = Contact.query.filter_by(user_id=int(user_id)).all()
        contact_list = [{"name": c.name, "phone": c.phone} for c in contacts]
        
        return jsonify({
            "msg": "SOS triggered",
            "alert_id": alert.id,
            "maps_link": maps_link,
            "notified_contacts": contact_list
        }), 201
    except Exception as e:
        print(f"ERROR in trigger_sos: {str(e)}")
        return jsonify({"msg": "Internal Server Error"}), 500

@app.route('/update-location', methods=['POST'])
@jwt_required()
def update_location():
    try:
        user_id = get_jwt_identity()
        data = request.get_json(force=True)
        # Update the latest active alert location
        alert = SOSAlert.query.filter_by(user_id=int(user_id), status='active').order_by(SOSAlert.timestamp.desc()).first()
        if alert:
            alert.latitude = data['latitude']
            alert.longitude = data['longitude']
            db.session.commit()
            return jsonify({"msg": "Location updated"}), 200
        return jsonify({"msg": "No active SOS alert found"}), 404
    except Exception as e:
        print(f"ERROR in update_location: {str(e)}")
        return jsonify({"msg": "Internal Server Error"}), 500

if __name__ == '__main__':
    app.run(debug=True, host='0.0.0.0', port=5000)
