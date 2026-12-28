# Cloud Task Manager

A web-based task management system written in Java. The same code runs on a local Ubuntu virtual machine and on an AWS EC2 Ubuntu instance.

Term project for CENG 459 Cloud Technologies (Project 8).

## Features

- Add and delete tasks
- Mark tasks as completed, or back to pending
- Filter by all, pending or completed
- Live statistics: total, pending, completed and progress
- Tasks are saved to a file and are still there after a restart
- Responsive page for desktop and mobile

## Technologies

- Java 21 with the built-in HTTP server (`com.sun.net.httpserver`)
- HTML, CSS and vanilla JavaScript
- No frameworks, build tools or database

## Install (Ubuntu 24.04)

```bash
sudo apt update
sudo apt install -y openjdk-21-jdk git
```

## Run

```bash
git clone https://github.com/nabil121001/cloud-task-manager.git
cd cloud-task-manager
javac Main.java
java Main
```

Open <http://localhost:8080>. Press `Ctrl+C` in the terminal to stop the server.

## Run on AWS EC2

1. Allow inbound TCP port 8080 in the instance's security group, preferably only from your own IP address.
2. Use the same install and run commands as above.
3. Open `http://EC2_PUBLIC_IP:8080`. Use `http`, not `https`.

To keep the server running after closing the SSH session:

```bash
nohup java Main > server.log 2>&1 &
```

To stop it: `pkill -f "java Main"`

The application has no login, so anyone who can reach port 8080 can change the tasks. Do not store private information in it.

## Project structure

```
Main.java        Java server, API and file storage
web/index.html   Page structure
web/style.css    Page design
web/app.js       Page behaviour, calls the API
data/tasks.txt   Saved tasks, created automatically and not uploaded to GitHub
```

## API

| Method | Address | Action |
|---|---|---|
| GET | `/api/tasks` | List tasks |
| POST | `/api/tasks` | Add a task (the body is the title) |
| PUT | `/api/tasks/{id}/toggle` | Switch between pending and completed |
| DELETE | `/api/tasks/{id}` | Delete a task |
